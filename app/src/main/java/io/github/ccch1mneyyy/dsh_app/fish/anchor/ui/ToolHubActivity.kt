package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AccountabilityEscalator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CustomRecurringTask
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveLockPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveQuotaMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchIntensityMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchLedgerAnalytics
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EyeThemeMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SchedulePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeSlotTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationPaceMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiLiveReport
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LocalQuizImporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.CampaignRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.BridgeProbeResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ProactivePushRouter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Unified Tool Hub (`🧰 功能总库`) keeping MainActivity completely uncluttered while preserving full depth:
 * 1) 📊 详细统计与时间账本
 * 2) 🗺️ 长期规划与多战役库
 * 3) 📜 动态治理条例与审计日志
 * 4) 🔒 纯娱乐冻结与题库门禁
 * 5) 🗂️ 长期记忆、碎片与 Obsidian 导出
 * 6) ⚙️ 模型 API 与系统体检
 */
class ToolHubActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var currentPage: String = PAGE_HOME
    private var appliedThemeSig: String = ""
    private var geminiLiveReport: GeminiLiveReport? = null
    private var geminiProbeInFlight = false
    private var geminiProbeAutoTriggered = false
    private var bridgeProbeResult: BridgeProbeResult? = null
    private var bridgeProbeInFlight = false
    private var bridgeProbeAutoTriggered = false
    private var dispatchFilterMode = "all"
    private lateinit var titleTv: TextView
    private lateinit var bodyCol: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentPage = intent?.getStringExtra(EXTRA_PAGE) ?: PAGE_HOME
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ClaudeTheme.bgColor(dark))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(10))
        }
        top.addView(
            ClaudeTheme.makeGhostChip(this, dark, "‹ 返回") {
                if (currentPage == PAGE_HOME) finish() else {
                    currentPage = PAGE_HOME
                    render()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        titleTv = ClaudeTheme.makeDisplayTitle(this, dark, "功能总库", 18.5f)
        top.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(top)
        root.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        bodyCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }
        root.addView(
            ScrollView(this).apply {
                isFillViewport = true
                addView(bodyCol)
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        setContentView(root)
        render()
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.dismissCapsule()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
            return
        }
        if (currentPage == PAGE_GEMINI_LIVE) {
            geminiProbeAutoTriggered = false
        }
        if (currentPage == PAGE_BRIDGE) {
            bridgeProbeAutoTriggered = false
        }
        render()
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.showOrUpdateCapsule(this)
        super.onPause()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentPage != PAGE_HOME) {
            currentPage = PAGE_HOME
            render()
        } else {
            super.onBackPressed()
        }
    }

    private fun render() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        bodyCol.removeAllViews()
        titleTv.text = when (currentPage) {
            PAGE_GEMINI_LIVE -> "Gemini Live 与共享回流"
            PAGE_BRIDGE -> "Tailscale 跨端联通"
            PAGE_DISPATCH -> "调度记录与时间统计"
            PAGE_STATS -> "用时账本与 24h 趋势"
            PAGE_REAL_TASKS -> "现实事务雷达"
            PAGE_CAMPAIGNS -> "长期战役"
            PAGE_RULES -> "治理条例"
            PAGE_LOCK_QUIZ -> "冻结与题库门禁"
            PAGE_MEMORY -> "记忆与 Obsidian 导出"
            PAGE_API -> "模型 API 配置"
            else -> "选项与功能总库"
        }
        when (currentPage) {
            PAGE_GEMINI_LIVE -> renderGeminiLivePage(dark, dp)
            PAGE_BRIDGE -> renderBridgePage(dark, dp)
            PAGE_DISPATCH -> renderDispatchLedgerPage(dark, dp)
            PAGE_STATS -> renderStatsPage(dark, dp)
            PAGE_REAL_TASKS -> renderRealTasksPage(dark, dp)
            PAGE_CAMPAIGNS -> renderCampaignsPage(dark, dp)
            PAGE_RULES -> renderRulesPage(dark, dp)
            PAGE_LOCK_QUIZ -> renderLockQuizPage(dark, dp)
            PAGE_MEMORY -> renderMemoryPage(dark, dp)
            PAGE_API -> renderApiPage(dark, dp)
            else -> renderHomeDirectory(dark, dp)
        }
        MotionKit.animatePageTransition(bodyCol)
    }

    private fun renderHomeDirectory(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val c = db.activeCampaign()
        val (shReady, _) = EntertainmentFreezeController.isShizukuReady()
        val exactReady = RefreezeAlarmReceiver.canScheduleExactAlarms(this)
        val overlayReady = RefreezeAlarmReceiver.canDrawOverlays(this)
        val usageAccess = UsageStatsCollector.hasUsageStatsAccess(this)
        val permReadyCount = listOf(shReady, exactReady, overlayReady, usageAccess).count { it }

        val geminiSnap = GeminiLiveProbe.collectSnapshotSync(this)
        val bankMin = YumaoPrefs.breakBankBalanceMin(this)
        val queuedCount = YumaoPrefs.queuedAiPushes(this).size
        val streak = YumaoPrefs.unansweredPopupStreak(this)
        val snoozed = YumaoPrefs.todaySnoozeCount(this)
        val bridgeCfg = YumaoPrefs.tailscaleBridgeConfig(this)
        val bridgeHostClean = TailscaleBridgeProtocol.normalizeHost(bridgeCfg.host)

        // 1. Clean 2x2 Bento Live Telemetry Grid
        fun makeBentoTile(
            eyebrow: String,
            headline: String,
            sub: String,
            accentColor: Int,
            onTap: () -> Unit,
        ): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            background = ClaudeTheme.buttonBackground(
                this@ToolHubActivity,
                ClaudeTheme.cardColor(dark),
                ClaudeTheme.rippleTintColor(dark),
                ClaudeTheme.hairlineColor(dark),
                radiusDp = 16,
            )
            setPadding(dp(14), dp(12), dp(14), dp(12))
            MotionKit.attachSpringPress(this, 0.97f)
            addView(ClaudeTheme.makeEyebrow(this@ToolHubActivity, dark, eyebrow).apply { setPadding(0, 0, 0, dp(4)) })
            addView(TextView(this@ToolHubActivity).apply {
                text = headline
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(accentColor)
            })
            addView(ClaudeTheme.makeMutedText(this@ToolHubActivity, dark, sub, 11.5f).apply {
                setPadding(0, dp(3), 0, 0)
            })
            setOnClickListener { onTap() }
        }

        val bentoTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bentoTop.addView(
            makeBentoTile(
                "GEMINI LIVE",
                if (geminiSnap.health.isHealthy) "就绪 · ${geminiSnap.usage.todayMin}m" else "待检查链路",
                if (queuedCount > 0) "待弹活卡片 ${queuedCount} 张" else "点击体检与复制 Gem",
                if (geminiSnap.health.isHealthy) ClaudeTheme.signalAccent() else ClaudeTheme.warnAmber(),
            ) {
                geminiProbeAutoTriggered = false
                currentPage = PAGE_GEMINI_LIVE
                render()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        bentoTop.addView(
            makeBentoTile(
                "放风金库",
                "${bankMin} min",
                if (streak > 0) "今日延后 $snoozed/2 · 连逃 $streak" else "12 种弹窗展厅可预览",
                if (streak >= 2) ClaudeTheme.errRed() else ClaudeTheme.signalAccent(),
            ) { showPopupGallerySheet() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        bodyCol.addView(
            bentoTop,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )

        val bentoBot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bentoBot.addView(
            makeBentoTile(
                "TAILSCALE 跨端",
                if (bridgeHostClean.isNotEmpty()) bridgeHostClean.take(15) else "未绑定电脑",
                "DeepTutor · Obsidian 桥",
                if (bridgeHostClean.isNotEmpty()) ClaudeTheme.inkPrimary(dark) else ClaudeTheme.inkMuted(dark),
            ) {
                bridgeProbeAutoTriggered = false
                currentPage = PAGE_BRIDGE
                render()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        bentoBot.addView(
            makeBentoTile(
                "权限与守卫",
                "$permReadyCount / 4 就绪",
                if (permReadyCount == 4) "Shizuku·悬浮·闹钟·统计" else "点此一键补齐后台权限",
                if (permReadyCount == 4) ClaudeTheme.signalAccent() else ClaudeTheme.warnAmber(),
            ) { showPermissionHealthSheet() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        bodyCol.addView(
            bentoBot,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(14) },
        )

        // 2. Unified Preferences & Proactivity Card
        val prefCard = ClaudeTheme.makeCard(this, dark)
        prefCard.addView(ClaudeTheme.makeEyebrow(this, dark, "视觉护眼 · 主动推面控制").apply { setPadding(0, 0, 0, dp(8)) })

        val curEyeMode = YumaoPrefs.eyeThemeMode(this)
        val eyeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        EyeThemeMode.entries.forEachIndexed { idx, mode ->
            val selected = mode.code == curEyeMode
            val chip = ClaudeTheme.makeStoneButton(this, dark, mode.shortLabel).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(6), dp(7), dp(6), dp(7))
                if (selected) {
                    background = ClaudeTheme.buttonBackground(
                        this@ToolHubActivity,
                        ClaudeTheme.primaryCtaFill(dark),
                        ClaudeTheme.primaryCtaPressed(dark),
                    )
                    setTextColor(ClaudeTheme.primaryCtaInk(dark))
                }
                setOnClickListener {
                    if (!selected) {
                        YumaoPrefs.setEyeThemeMode(this@ToolHubActivity, mode.code)
                        ClaudeTheme.syncTheme(this@ToolHubActivity)
                        recreate()
                    }
                }
            }
            eyeRow.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < EyeThemeMode.entries.lastIndex) marginEnd = dp(6)
                },
            )
        }
        prefCard.addView(
            eyeRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) },
        )

        val rulesNow = db.rulesMap()
        val curMinGap = GovernanceRules.resolveInt(rulesNow, GovernanceRules.KEY_PROACTIVE_MIN_GAP_MIN, 45)
        val highFreq = curMinGap <= 30
        val paceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(false to "常规节奏 · 45–85m", true to "高频接管 · 25–45m").forEachIndexed { idx, (isHigh, lbl) ->
            val selected = (isHigh == highFreq)
            val b = ClaudeTheme.makeStoneButton(this, dark, lbl).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(8), dp(7), dp(8), dp(7))
                if (selected) {
                    background = ClaudeTheme.buttonBackground(
                        this@ToolHubActivity,
                        ClaudeTheme.primaryCtaFill(dark),
                        ClaudeTheme.primaryCtaPressed(dark),
                    )
                    setTextColor(ClaudeTheme.primaryCtaInk(dark))
                }
                setOnClickListener {
                    if (!selected) {
                        val minV = if (isHigh) "25" else "45"
                        val maxV = if (isHigh) "45" else "85"
                        db.updateRuleWithAudit(GovernanceRules.KEY_PROACTIVE_MIN_GAP_MIN, minV, "user", "切换推面频率")
                        db.updateRuleWithAudit(GovernanceRules.KEY_PROACTIVE_MAX_GAP_MIN, maxV, "user", "切换推面频率")
                        RefreezeAlarmReceiver.scheduleNextProactivePopup(this@ToolHubActivity)
                        Toast.makeText(this@ToolHubActivity, "已切至「$lbl」并重新布防", Toast.LENGTH_SHORT).show()
                        render()
                    }
                }
            }
            paceRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx == 0) marginEnd = dp(6)
            })
        }
        prefCard.addView(
            paceRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) },
        )

        val guardSw = Switch(this).apply {
            text = "语锚轻守卫（早晚自动推面 · 灰区 25m 漏电狙击）"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = ClaudeTheme.thickBodyTypeface()
            isChecked = YumaoPrefs.guardianEnabled(this@ToolHubActivity)
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setPadding(0, dp(2), 0, dp(10))
            setOnCheckedChangeListener { _, checked ->
                YumaoPrefs.setGuardianEnabled(this@ToolHubActivity, checked)
                if (checked) {
                    AnchorGuardianService.startIfEnabled(this@ToolHubActivity)
                    Toast.makeText(this@ToolHubActivity, "已开启轻守卫常驻感知", Toast.LENGTH_SHORT).show()
                } else {
                    AnchorGuardianService.stop(this@ToolHubActivity)
                    Toast.makeText(this@ToolHubActivity, "已暂停轻守卫", Toast.LENGTH_SHORT).show()
                }
            }
        }
        prefCard.addView(guardSw)
        val entryVerdictSw = Switch(this).apply {
            text = "进应用主动裁决（开屏亮红绿灯 + 推入锁机主流程）"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            isChecked = YumaoPrefs.entryVerdictEnabled(this@ToolHubActivity)
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setPadding(0, 0, 0, dp(8))
            setOnCheckedChangeListener { _, checked ->
                YumaoPrefs.setEntryVerdictEnabled(this@ToolHubActivity, checked)
            }
        }
        prefCard.addView(entryVerdictSw)
        val ttsSw = Switch(this).apply {
            text = "离线语音主动开口播报 (TTS 裁决与锁机督战)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            isChecked = YumaoPrefs.voiceBroadcastEnabled(this@ToolHubActivity)
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setPadding(0, 0, 0, dp(10))
            setOnCheckedChangeListener { _, checked ->
                YumaoPrefs.setVoiceBroadcastEnabled(this@ToolHubActivity, checked)
            }
        }
        prefCard.addView(ttsSw)
        prefCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "全功能弹窗展厅（12 种形态预览）").apply {
                setOnClickListener { showPopupGallerySheet() }
            },
        )
        bodyCol.addView(prefCard)

        // 3. Clean 3-Section Grouped Directory
        // Group A: AI & Cross-Device Linkage
        bodyCol.addView(ClaudeTheme.makeEyebrow(this, dark, "AI 与跨端联通").apply { setPadding(dp(4), dp(2), 0, dp(6)) })
        val aiCard = ClaudeTheme.makeCard(this, dark).apply { setPadding(dp(16), dp(6), dp(16), dp(6)) }
        aiCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "01",
                "Gemini Live 检测与共享回流",
                "${geminiSnap.detailHint.take(28)} · 活弹窗 ${queuedCount} 张",
                if (geminiSnap.health.isHealthy) "就绪" else "待检",
            ) {
                geminiProbeAutoTriggered = false
                currentPage = PAGE_GEMINI_LIVE
                render()
            },
        )
        aiCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        aiCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "02",
                "Tailscale 跨端桥（DeepTutor · Obsidian）",
                if (bridgeHostClean.isNotEmpty()) "主机 $bridgeHostClean · ${YumaoPrefs.lastBridgeSyncStatus(this).take(24)}" else "直连电脑 DeepTutor :8001 与 Obsidian 仓库自动同步",
                if (bridgeHostClean.isNotEmpty()) "已绑" else "配置",
            ) {
                bridgeProbeAutoTriggered = false
                currentPage = PAGE_BRIDGE
                render()
            },
        )
        bodyCol.addView(aiCard)

        // Group B: Daily Execution & Anti-Drift
        bodyCol.addView(ClaudeTheme.makeEyebrow(this, dark, "日常推进与防爆雷").apply { setPadding(dp(4), dp(2), 0, dp(6)) })
        val execCard = ClaudeTheme.makeCard(this, dark).apply { setPadding(dp(16), dp(6), dp(16), dp(6)) }
        val todayDispatch = db.summarizeDispatchLogs(days = 1)
        val nextPushStr = DispatchLedgerAnalytics.formatUpcomingCountdown(YumaoPrefs.nextProactivePopupWallMs(this))
        execCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "03",
                "调度记录与时间统计",
                "今日触发 ${todayDispatch.totalDispatched} 次 · 履约 ${todayDispatch.fulfillmentRatePct}% · 锁机 ${todayDispatch.totalFocusMin}m · 下轮 $nextPushStr",
                "${todayDispatch.fulfillmentRatePct}%",
            ) { currentPage = PAGE_DISPATCH; render() },
        )
        execCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        execCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "04",
                "用时账本与 24h 节律",
                if (usageAccess) "分 App 精细时长 · 24h 时间轴 · 近 30 天均值" else "尚未授权使用情况访问 · 点此去授权",
                if (usageAccess) "已就绪" else "待授权",
            ) { currentPage = PAGE_STATS; render() },
        )
        execCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        val openRealList = db.listOpenRealTasks(20)
        val topReal = RealWorldTaskEngine.pickTopUrgentTask(openRealList)
        execCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "05",
                "现实事务防爆雷雷达",
                if (topReal != null) {
                    "最近：${topReal.title.take(18)} (${RealWorldTaskEngine.formatUrgencyTag(topReal)}) · 起手：${topReal.firstStep.take(14)}"
                } else {
                    "就医/社保/求职/家务杂事 3 秒录入并拆出 2 分钟起手"
                },
                if (openRealList.isNotEmpty()) "${openRealList.size}项" else "空闲",
            ) { currentPage = PAGE_REAL_TASKS; render() },
        )
        execCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        execCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "06",
                "长期规划与多战役库",
                "${c.name} (${c.doneUnits}/${c.targetUnits}${c.unitLabel}) · 备考/求职/上班切换",
            ) { currentPage = PAGE_CAMPAIGNS; render() },
        )
        bodyCol.addView(execCard)

        // Group C: System Rules & Vault
        bodyCol.addView(ClaudeTheme.makeEyebrow(this, dark, "制度护栏与档案系统").apply { setPadding(dp(4), dp(2), 0, dp(6)) })
        val sysCard = ClaudeTheme.makeCard(this, dark).apply { setPadding(dp(16), dp(6), dp(16), dp(6)) }
        sysCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "07",
                "娱乐冻结与题库门禁",
                "黑名单 ${YumaoPrefs.blacklistPackages(this).size} 个 · 题库 ${db.quizBankCount()} 题",
            ) { currentPage = PAGE_LOCK_QUIZ; render() },
        )
        sysCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        sysCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "08",
                "动态治理条例库",
                "${db.listRules().size} 条生效规则 · AI 调校审计日志",
            ) { currentPage = PAGE_RULES; render() },
        )
        sysCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        sysCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "09",
                "记忆档案与 Obsidian 导出",
                "碎片 · 口诀 · 72h 死线 · 手动 Markdown 复制",
            ) { currentPage = PAGE_MEMORY; render() },
        )
        sysCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        sysCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "10",
                "可选模型 API 配置",
                if (YumaoPrefs.apiKey(this).isNotBlank()) "模型：${YumaoPrefs.apiModel(this)}" else "不配 API 也可全功能配合官方 Gemini App 使用",
            ) { currentPage = PAGE_API; render() },
        )
        bodyCol.addView(sysCard)
    }

    private fun showPermissionHealthSheet() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val (shReady, shCode) = EntertainmentFreezeController.isShizukuReady()
        val exactReady = RefreezeAlarmReceiver.canScheduleExactAlarms(this)
        val overlayReady = RefreezeAlarmReceiver.canDrawOverlays(this)
        val usageReady = UsageStatsCollector.hasUsageStatsAccess(this)

        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "系统权限与后台保活体检",
            subtitle = "确保锁屏外弹窗拉起、闹钟准时复冻与分 App 用时统计正常工作",
        ) { col, dialog ->
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this, dark, "01", "Shizuku 静默冻结授权",
                    if (shReady) "在线运行中，可按单 App 精准放风" else "状态：$shCode（未激活时仍可使用伴侣模式）",
                    if (shReady) "● 在线" else "去激活",
                ) {
                    dialog.dismiss()
                    if (!EntertainmentFreezeController.openShizukuApp(this)) {
                        Toast.makeText(this, "请先安装 Shizuku", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this, dark, "02", "精确闹钟与提醒权限",
                    if (exactReady) "已授权，放风到期与专注局准时触发" else "未开启可能导致 OriginOS 推迟自动复冻",
                    if (exactReady) "● 就绪" else "去开启",
                ) {
                    dialog.dismiss()
                    RefreezeAlarmReceiver.openExactAlarmSettings(this)
                },
            )
            col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this, dark, "03", "悬浮窗（显示在其他应用上层）",
                    if (overlayReady) "已授权，可主动把思考与功能弹窗推到最前" else "未开启则仅能发通知栏提醒",
                    if (overlayReady) "● 就绪" else "去开启",
                ) {
                    dialog.dismiss()
                    RefreezeAlarmReceiver.openOverlaySettings(this)
                },
            )
            col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this, dark, "04", "使用情况访问权限 (UsageStats)",
                    if (usageReady) "已授权，实时审计正事/灰区/Gemini时长" else "开启后才可统计分 App 分钟与亮屏狙击",
                    if (usageReady) "● 就绪" else "去授权",
                ) {
                    dialog.dismiss()
                    UsageStatsCollector.openUsageAccessSettings(this)
                },
            )
            col.addView(
                ClaudeTheme.makeMutedText(
                    this,
                    dark,
                    "vivo / OriginOS 额外必看：点下方按钮进系统「应用详情 → 权限 → 允许后台弹出界面」，并在「耗电管理」开启「允许后台高耗电」。",
                    12f,
                ).apply { setPadding(0, dp(10), 0, dp(8)) },
            )
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "打开系统应用详情（OriginOS 后台弹出）").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        RefreezeAlarmReceiver.openAppDetailsSettings(this@ToolHubActivity)
                    }
                },
            )
        }.show()
    }

    private fun showPopupGallerySheet() {
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "全功能弹窗展厅（12 种形态预览）",
            subtitle = "F1–F5 为功能直推台 · C1–C7 为思维与防逃逸验收卡（预览按返回键退出）",
        ) { col, dialog ->
            data class GalleryEntry(
                val idx: String,
                val title: String,
                val sub: String,
                val badge: String,
                val onLaunch: () -> Unit,
            )
            val entries = ArrayList<GalleryEntry>()
            entries.add(
                GalleryEntry("00", "智能上下文直推（实测）", "按当前时段/用时/历史自动决定推功能台还是思考卡", "实测") {
                    ProactivePushRouter.dispatchSmartPush(this@ToolHubActivity, triggerReasonOverride = "手动试弹 · 智能上下文直推")
                },
            )
            FeaturePushStage.entries.forEachIndexed { i, st ->
                entries.add(
                    GalleryEntry("F${i + 1}", st.label, st.subtitle, "功能台") {
                        startActivity(
                            Intent(this@ToolHubActivity, FeaturePushActivity::class.java).apply {
                                putExtra(FeaturePushActivity.EXTRA_STAGE, st.code)
                                putExtra(FeaturePushActivity.EXTRA_PREVIEW_MODE, true)
                                if (st == FeaturePushStage.BREAK_BANK_VAULT) {
                                    putExtra(FeaturePushActivity.EXTRA_DEPOSIT_BONUS_MIN, 15)
                                }
                            },
                        )
                    },
                )
            }
            data class CardPreview(val idx: String, val title: String, val sub: String, val kind: ProactiveCardKind, val rescue: Boolean = false)
            val cardItems = listOf(
                CardPreview("C1", "极简局中脉冲底卡", "45m 专注局第 10/20/30m 底部进度条与状态快选芯片", ProactiveCardKind.CHECKPOINT_10M),
                CardPreview("C2", "考编闪测答题卡", "居中答题卡 · 带 A/B/C/D 选项徽标高亮条", ProactiveCardKind.QUIZ_FLASH),
                CardPreview("C3", "现实事务工单卡", "左侧紧迫色条 · 拖延点数条 · 2 分钟起手卡片", ProactiveCardKind.REAL_TASK_PUSH),
                CardPreview("C4", "用时照妖镜仪表盘", "2×2 实测分钟数仪表格 · 灰区/正事/解锁一目了然", ProactiveCardKind.USAGE_MIRROR),
                CardPreview("C5", "苏格拉底辩论引号卡", "垂直语义竖线引语栏 · 三颗逻辑起手胶囊 + Gemini 辩论", ProactiveCardKind.DEBATE_CHALLENGE),
                CardPreview("C6", "排程 / 72h 雷达卡", "双栏战役进度摘要 + 72h 盲区四项快选芯片", ProactiveCardKind.RADAR_CHECK),
                CardPreview("C7", "低门槛破冰抢救态", "连续逃避或卡死时的 10m 破冰起手与卡因快选面板", ProactiveCardKind.SCHEDULE_COMMIT, rescue = true),
            )
            cardItems.forEach { ci ->
                entries.add(
                    GalleryEntry(ci.idx, ci.title, ci.sub, "思考卡") {
                        startActivity(
                            Intent(this@ToolHubActivity, ProactivePopupActivity::class.java).apply {
                                putExtra(ProactivePopupActivity.EXTRA_FORCE_KIND, ci.kind.name)
                                putExtra(ProactivePopupActivity.EXTRA_PREVIEW_MODE, true)
                                putExtra(ProactivePopupActivity.EXTRA_TRIGGER_REASON, "视觉预览 · ${ci.title}")
                                if (ci.rescue) putExtra(ProactivePopupActivity.EXTRA_RESCUE_MODE, true)
                            },
                        )
                    },
                )
            }

            entries.forEachIndexed { i, item ->
                if (i > 0) col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
                col.addView(
                    ClaudeTheme.makeIndexedRowItem(
                        this,
                        dark,
                        item.idx,
                        item.title,
                        item.sub,
                        item.badge,
                    ) {
                        dialog.dismiss()
                        item.onLaunch()
                    },
                )
            }
        }.show()
    }

    private fun triggerGeminiNetworkProbe() {
        if (geminiProbeInFlight) return
        geminiProbeInFlight = true
        GeminiLiveProbe.probeAsync(this, testReachability = true) { report ->
            geminiLiveReport = report
            geminiProbeInFlight = false
            main.post {
                if (!isFinishing && currentPage == PAGE_GEMINI_LIVE) {
                    render()
                }
            }
        }
    }

    private fun renderGeminiLivePage(dark: Boolean, dp: (Int) -> Int) {
        val report = geminiLiveReport ?: GeminiLiveProbe.collectSnapshotSync(this).also {
            geminiLiveReport = it
        }
        if (!geminiProbeAutoTriggered) {
            geminiProbeAutoTriggered = true
            triggerGeminiNetworkProbe()
        }

        // Card 1: Real-time Status Hero Card
        val heroCard = ClaudeTheme.makeCard(this, dark)
        val badgeColor = when {
            report.health.name == "LIVE_ACTIVE" -> ClaudeTheme.okGreen()
            report.health.isHealthy -> ClaudeTheme.okGreen()
            report.health.name == "NETWORK_BLOCKED" -> ClaudeTheme.warnAmber()
            else -> ClaudeTheme.errRed()
        }
        val probeBadgeSuffix = if (geminiProbeInFlight) " · 链路探测中…" else ""
        val statusBadge = ClaudeTheme.makePillBadge(this, dark, "● ${report.health.label}$probeBadgeSuffix", badgeColor).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) }
        }
        heroCard.addView(statusBadge)
        MotionKit.startPulseBreath(statusBadge, minAlpha = 0.72f, periodMs = 1800L)
        heroCard.addView(
            ClaudeTheme.makeDisplayTitle(this, dark, report.headline, 19.5f).apply {
                setPadding(0, 0, 0, dp(6))
            },
        )
        heroCard.addView(
            ClaudeTheme.makeBodyText(this, dark, report.detailHint, 13.5f).apply {
                setPadding(0, 0, 0, dp(14))
            },
        )
        heroCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "复制最新账本并启动 Gemini Live").apply {
                setOnClickListener {
                    val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@ToolHubActivity, copyBriefFirst = true)
                    Toast.makeText(this@ToolHubActivity, msg, Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )
        val secondaryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secondaryRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, if (geminiProbeInFlight) "测速中…" else "立即重测链路").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                isEnabled = !geminiProbeInFlight
                setOnClickListener {
                    geminiProbeAutoTriggered = true
                    triggerGeminiNetworkProbe()
                    render()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        secondaryRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "直接打开 Gemini").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@ToolHubActivity, copyBriefFirst = false)
                    Toast.makeText(this@ToolHubActivity, msg, Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        heroCard.addView(secondaryRow)

        if (report.bardInfo.suspended || report.googleHostInfo.suspended ||
            (report.bardInfo.installed && !report.bardInfo.enabled) ||
            (report.googleHostInfo.installed && !report.googleHostInfo.enabled)
        ) {
            heroCard.addView(
                ClaudeTheme.makeTerracottaButton(this, "紧急解冻 Gemini / Google 宿主").apply {
                    setOnClickListener {
                        EntertainmentFreezeController.unsuspendSpecificPackages(
                            this@ToolHubActivity,
                            ProtectedAppPolicy.GEMINI_PACKAGES.toList(),
                            "gemini_live_recovery",
                        ) { _, msg ->
                            main.post {
                                Toast.makeText(this@ToolHubActivity, msg, Toast.LENGTH_LONG).show()
                                geminiLiveReport = null
                                geminiProbeAutoTriggered = false
                                render()
                            }
                        }
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(8) },
            )
        }
        bodyCol.addView(heroCard)

        // Card 2: Today's Gemini Live Activity 2x2 Mini Stat Grid
        val statCard = ClaudeTheme.makeCard(this, dark)
        statCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Gemini 共脑与语音实时监测"))

        fun makeStatCell(
            label: String,
            value: String,
            accentValue: Boolean = false,
            animatedTarget: Int? = null,
            animatedSuffix: String = "",
        ): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ClaudeTheme.softCardDrawable(this@ToolHubActivity, dark, 12)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                addView(ClaudeTheme.makeMutedText(this@ToolHubActivity, dark, label, 11.5f))
                val valTv = TextView(this@ToolHubActivity).apply {
                    text = value
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    typeface = ClaudeTheme.monoBoldTypeface()
                    setTextColor(if (accentValue) ClaudeTheme.signalAccent() else ClaudeTheme.inkPrimary(dark))
                    setPadding(0, dp(3), 0, 0)
                }
                addView(valTv)
                if (animatedTarget != null) {
                    MotionKit.animateNumberCounter(valTv, animatedTarget, suffix = animatedSuffix, durationMs = 340L)
                }
            }

        val lastHhmm = if (report.usage.lastActiveWallMs > 0L) {
            SimpleDateFormat("HH:mm", Locale.US).format(Date(report.usage.lastActiveWallMs))
        } else "今日未用"
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(
            makeStatCell("今日共脑时长", "${report.usage.todayMin}m", report.usage.todayMin > 0, animatedTarget = report.usage.todayMin, animatedSuffix = "m"),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        row1.addView(
            makeStatCell("今日启动次数", "${report.usage.todayLaunches} 次", animatedTarget = report.usage.todayLaunches, animatedSuffix = " 次"),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        statCard.addView(
            row1,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(
            makeStatCell("最近活跃", if (report.usage.activeWithin5Min) "$lastHhmm · 5m内" else lastHhmm, report.usage.activeWithin5Min),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        row2.addView(
            makeStatCell(
                "语音音频通道",
                if (report.audioInComm) "● 语音占用中" else "○ 空闲待命",
                report.audioInComm,
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        statCard.addView(
            row2,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )
        statCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "近 7 天累计共脑 ${report.usage.recent7dMin} 分钟（最近一次单段 ${report.usage.lastSessionMin}m）。",
                12f,
            ),
        )
        if (!report.usageAccessGranted) {
            statCard.addView(
                ClaudeTheme.makeStoneButton(this, dark, "授予「使用情况访问」以实时探测 Gemini 活跃时长").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener { UsageStatsCollector.openUsageAccessSettings(this@ToolHubActivity) }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(8) },
            )
        }
        bodyCol.addView(statCard)

        // Card 3: Core Diagnostics Checklist (01..04)
        val diagCard = ClaudeTheme.makeCard(this, dark)
        diagCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "宿主与网络链路四项体检"))

        fun pkgStatusText(p: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageProbeInfo): Pair<String, String> {
            val sub = "${p.pkg} · ${if (p.constitutionallyProtected) "宪法防冻白名单" else "未受保护"}"
            val trail = when {
                !p.installed -> "未安装"
                p.suspended -> "已冻结!"
                !p.enabled -> "已停用!"
                else -> "v${p.versionName.take(10)}"
            }
            return sub to trail
        }

        val (bardSub, bardTrail) = pkgStatusText(report.bardInfo)
        diagCard.addView(ClaudeTheme.makeIndexedRowItem(this, dark, "01", report.bardInfo.label, bardSub, bardTrail) {
            val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@ToolHubActivity, copyBriefFirst = false)
            Toast.makeText(this@ToolHubActivity, msg, Toast.LENGTH_SHORT).show()
        })
        diagCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        val (gSub, gTrail) = pkgStatusText(report.googleHostInfo)
        diagCard.addView(ClaudeTheme.makeIndexedRowItem(this, dark, "02", report.googleHostInfo.label, gSub, gTrail) {})
        diagCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        val (gmsSub, gmsTrail) = pkgStatusText(report.gmsInfo)
        diagCard.addView(ClaudeTheme.makeIndexedRowItem(this, dark, "03", report.gmsInfo.label, gmsSub, gmsTrail) {})
        diagCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        val netSub = "${if (report.hasNetwork) "网络在线" else "无网络"} · ${if (report.vpnActive) "已开启 VPN/代理" else "未检出系统 VPN"} · ${report.reachabilityNote}"
        val netTrail = when {
            geminiProbeInFlight -> "探测中"
            report.reachabilityOk == true -> "${report.reachabilityLatencyMs ?: 0}ms"
            report.reachabilityOk == false -> "不通"
            else -> "待测"
        }
        diagCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, dark, "04", "Google / Gemini API 连通性", netSub, netTrail) {
                geminiProbeAutoTriggered = true
                triggerGeminiNetworkProbe()
                render()
            },
        )
        bodyCol.addView(diagCard)

        // Card 4: Clipboard / Share Two-Way Bridge, Gem Blueprint & Queued Pushes
        val bridgeCard = ClaudeTheme.makeCard(this, dark)
        bridgeCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "无 API 官方 Gemini 双向回流与 Gem 设定"))
        val queuedNow = YumaoPrefs.queuedAiPushes(this)
        bridgeCard.addView(
            ClaudeTheme.makePillBadge(
                this,
                dark,
                "● 当前待弹活弹窗队列：${queuedNow.size} 张（【推面】写入后自动替代固定模板）",
                if (queuedNow.isNotEmpty()) ClaudeTheme.signalAccent() else ClaudeTheme.inkMuted(dark),
            ).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) }
            },
        )
        bridgeCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "复制「语锚参谋」Gemini Gem 永久设定稿").apply {
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚参谋 Gem 设定", GeminiBridgeParser.buildGeminiGemBlueprint()))
                    Toast.makeText(this@ToolHubActivity, "已复制 Gem 系统设定：贴进 Gemini 新建 Gem 即可产出【推面】与指令", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) },
        )
        val clipStatus = when {
            report.clipboardHasDirective -> "检测到剪贴板中有待核销的【语锚指令】，点击下方按钮立刻入账！"
            report.clipboardHasBrief -> "剪贴板已备好最新【外脑工单】，可直接打开 Gemini 粘贴开聊。"
            else -> "支持系统「分享 → 语锚」直接回传 Gemini 回复，或离开 Gemini 后自动弹 10 秒落账卡。"
        }
        bridgeCard.addView(
            ClaudeTheme.makeBodyText(this, dark, clipStatus, 13f).apply {
                setPadding(0, 0, 0, dp(10))
            },
        )
        if (report.clipboardHasDirective) {
            bridgeCard.addView(
                ClaudeTheme.makeTerracottaButton(this, "立即核销剪贴板【语锚指令】").apply {
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clipText = if (cm != null && cm.hasPrimaryClip()) {
                            cm.primaryClip?.getItemAt(0)?.coerceToText(this@ToolHubActivity)?.toString().orEmpty().trim()
                        } else ""
                        val parsed = GeminiBridgeParser.parseSharedText(clipText)
                        val dir = parsed.directive
                        if (dir == null && parsed.queuedPushes.isEmpty() && parsed.schedulePatch == null && parsed.customTasks.isEmpty()) {
                            Toast.makeText(this@ToolHubActivity, "未解析到有效【语锚指令/推面/调度设定】", Toast.LENGTH_SHORT).show()
                        } else {
                            if (dir != null) {
                                val (_, msg, badges) = YumaoApiAgent.executeDirective(this@ToolHubActivity, dir)
                                YumaoDb.get(this@ToolHubActivity).appendChatMessage("assistant", msg, toolBadges = badges, moodTag = "外脑核销")
                            }
                            if (parsed.queuedPushes.isNotEmpty()) {
                                YumaoPrefs.enqueueAiPushes(this@ToolHubActivity, parsed.queuedPushes)
                            }
                            if (parsed.schedulePatch != null) {
                                val curPol = YumaoPrefs.schedulePolicy(this@ToolHubActivity)
                                if (curPol.allowGeminiOverride) {
                                    YumaoPrefs.saveSchedulePolicy(this@ToolHubActivity, parsed.schedulePatch.applyTo(curPol))
                                }
                            }
                            parsed.customTasks.forEach { t -> YumaoDb.get(this@ToolHubActivity).upsertCustomTaskSource(t) }
                            Toast.makeText(
                                this@ToolHubActivity,
                                "已核销入库（含 ${parsed.queuedPushes.size} 活弹窗 / ${parsed.customTasks.size} 任务源）",
                                Toast.LENGTH_LONG,
                            ).show()
                            geminiLiveReport = null
                            render()
                        }
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) },
            )
        }
        val recentLinks = YumaoDb.get(this).listMemories(kindFilter = "unlock_gemini", limit = 5)
        if (recentLinks.isNotEmpty()) {
            bridgeCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            bridgeCard.addView(
                ClaudeTheme.makeEyebrow(this, dark, "最近联动与放风记录").apply {
                    setPadding(0, dp(10), 0, dp(4))
                },
            )
            recentLinks.forEach { m ->
                bridgeCard.addView(
                    ClaudeTheme.makeMutedText(this, dark, "• ${m.day} · ${m.title}（${m.content.take(38)}）", 12f)
                        .apply { setPadding(0, dp(2), 0, dp(2)) },
                )
            }
        }
        bodyCol.addView(bridgeCard)
    }

    private fun triggerBridgeProbe() {
        if (bridgeProbeInFlight) return
        bridgeProbeInFlight = true
        TailscaleBridgeClient.probeNodesAsync(this) { res ->
            bridgeProbeResult = res
            bridgeProbeInFlight = false
            main.post {
                if (!isFinishing && currentPage == PAGE_BRIDGE) render()
            }
        }
    }

    private fun renderBridgePage(dark: Boolean, dp: (Int) -> Int) {
        val cfg = YumaoPrefs.tailscaleBridgeConfig(this)
        if (!bridgeProbeAutoTriggered && TailscaleBridgeProtocol.normalizeHost(cfg.host).isNotEmpty()) {
            bridgeProbeAutoTriggered = true
            triggerBridgeProbe()
        }

        // Card 1: Host & Ports Config
        val cfgCard = ClaudeTheme.makeCard(this, dark)
        cfgCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Tailscale / 局域网电脑节点"))
        cfgCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "填入电脑的 Tailscale IP（100.x.y.z / *.ts.net）或家庭 Wi-Fi IP，外出走 4G/5G 也能安全直连电脑 DeepTutor 与 Obsidian 仓库。",
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )
        val hostEt = ClaudeTheme.makeEditText(this, dark, "主机 IP 或域名（例：100.88.12.34）").apply {
            setText(cfg.host)
        }
        cfgCard.addView(hostEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val portRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val apiPortEt = ClaudeTheme.makeEditText(this, dark, "Tutor API 8001").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(cfg.deepTutorApiPort.toString())
        }
        val webPortEt = ClaudeTheme.makeEditText(this, dark, "Tutor 网页 3782").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(cfg.deepTutorWebPort.toString())
        }
        val obsPortEt = ClaudeTheme.makeEditText(this, dark, "Obsidian 8765").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(cfg.obsidianBridgePort.toString())
        }
        portRow.addView(apiPortEt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        portRow.addView(webPortEt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        portRow.addView(obsPortEt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        cfgCard.addView(portRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val tokenEt = ClaudeTheme.makeEditText(this, dark, "可选鉴权口令 X-Yumao-Token（留空表示免校验）").apply {
            setText(cfg.authToken)
        }
        cfgCard.addView(tokenEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val autoSyncSw = Switch(this).apply {
            text = "晚间封账 / 分享回流后自动同步到 Obsidian 01_Inbox_Raw/"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            isChecked = cfg.autoSyncEnabled
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setPadding(0, dp(6), 0, dp(10))
        }
        cfgCard.addView(autoSyncSw)

        cfgCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "保存配置并探测三节点").apply {
                setOnClickListener {
                    val cleanHost = TailscaleBridgeProtocol.normalizeHost(hostEt.text.toString())
                    if (hostEt.text.toString().isNotBlank() && cleanHost.isEmpty()) {
                        Toast.makeText(this@ToolHubActivity, "主机格式无效，请填纯 IP 或域名（不含 http://）", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val nextCfg = TailscaleBridgeConfig(
                        host = cleanHost,
                        deepTutorApiPort = apiPortEt.text.toString().toIntOrNull()?.coerceIn(1, 65535) ?: 8001,
                        deepTutorWebPort = webPortEt.text.toString().toIntOrNull()?.coerceIn(1, 65535) ?: 3782,
                        obsidianBridgePort = obsPortEt.text.toString().toIntOrNull()?.coerceIn(1, 65535) ?: 8765,
                        authToken = tokenEt.text.toString().trim(),
                        autoSyncEnabled = autoSyncSw.isChecked,
                    )
                    YumaoPrefs.saveTailscaleBridgeConfig(this@ToolHubActivity, nextCfg)
                    bridgeProbeAutoTriggered = true
                    triggerBridgeProbe()
                    Toast.makeText(this@ToolHubActivity, "已保存配置，正在测通…", Toast.LENGTH_SHORT).show()
                    render()
                }
            },
        )
        bodyCol.addView(cfgCard)

        // Card 2: Three-Node Live Probe & Cross-Device Actions
        val probeCard = ClaudeTheme.makeCard(this, dark)
        probeCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "三节点实时探活与同步控制台"))
        val p = bridgeProbeResult
        val vpnOn = p?.tailscaleVpnActive ?: TailscaleBridgeClient.hasVpnTransport(this)
        val tsTag = if (TailscaleBridgeProtocol.isLikelyTailscaleIp(cfg.host)) "Tailscale 私网" else "普通地址"
        probeCard.addView(
            ClaudeTheme.makePillBadge(
                this,
                dark,
                when {
                    bridgeProbeInFlight -> "● 正在探测 DeepTutor 与 Obsidian 桥…"
                    p != null -> "● ${p.summary}"
                    else -> "○ ${if (vpnOn) "VPN 已开" else "未开 VPN"} · $tsTag"
                },
                when {
                    p?.obsidianBridgeOk == true || p?.deepTutorApiOk == true -> ClaudeTheme.okGreen()
                    else -> ClaudeTheme.warnAmber()
                },
            ).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) }
            },
        )
        probeCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this, dark, "01", "DeepTutor 后端 API (:${cfg.deepTutorApiPort})",
                TailscaleBridgeProtocol.deepTutorApiHealthUrl(cfg).ifBlank { "未填写主机" },
                if (p?.deepTutorApiOk == true) "${p.deepTutorApiMs ?: 0}ms" else "未通",
            ) { triggerBridgeProbe(); render() },
        )
        probeCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        probeCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this, dark, "02", "DeepTutor Web 工作台 (:${cfg.deepTutorWebPort})",
                TailscaleBridgeProtocol.deepTutorWebUrl(cfg).ifBlank { "未填写主机" },
                if (p?.deepTutorWebOk == true) "可达" else "打开",
            ) {
                val (_, m) = TailscaleBridgeClient.openDeepTutorInBrowser(this@ToolHubActivity)
                Toast.makeText(this@ToolHubActivity, m, Toast.LENGTH_SHORT).show()
            },
        )
        probeCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        probeCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this, dark, "03", "Obsidian 仓库同步桥 (:${cfg.obsidianBridgePort})",
                "上次同步：${YumaoPrefs.lastBridgeSyncStatus(this)}",
                if (p?.obsidianBridgeOk == true) "${p.obsidianBridgeMs ?: 0}ms" else "待连",
            ) { triggerBridgeProbe(); render() },
        )
        probeCard.addView(View(this).apply { minimumHeight = dp(10) })
        probeCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "立即双向同步 Obsidian（写 01_Inbox_Raw + 拉取推面/题库）").apply {
                setOnClickListener {
                    Toast.makeText(this@ToolHubActivity, "正在同步今日账本与碎片到电脑…", Toast.LENGTH_SHORT).show()
                    TailscaleBridgeClient.syncToObsidianPcAsync(this@ToolHubActivity) { _, msg ->
                        main.post {
                            Toast.makeText(this@ToolHubActivity, msg, Toast.LENGTH_LONG).show()
                            if (!isFinishing && currentPage == PAGE_BRIDGE) render()
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        val actRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "浏览器打开 DeepTutor").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    val (_, m) = TailscaleBridgeClient.openDeepTutorInBrowser(this@ToolHubActivity)
                    Toast.makeText(this@ToolHubActivity, m, Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        actRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "重测节点").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { triggerBridgeProbe(); render() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f),
        )
        probeCard.addView(actRow)
        bodyCol.addView(probeCard)

        // Card 3: Zero-Dependency PC Python Bridge Generator
        val scriptCard = ClaudeTheme.makeCard(this, dark)
        scriptCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "电脑端零依赖同步服务 (yumao_pc_bridge.py)"))
        scriptCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "严格遵循防污染护栏：手机同步只写入电脑 Vault 的 `01_Inbox_Raw/Yumao_Sync_<日期>.md`（绝不篡改核心模型区）；" +
                    "未来电脑端 Gemini/MCP/DeepTutor 只需往 `02_Staging_Review/yumao_outbound_pushes.json` 写入 `pending_pushes` 或 `quiz_items`，手机同步时自动拉回弹窗和题库。",
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )
        scriptCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "一键复制 yumao_pc_bridge.py 源码").apply {
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("yumao_pc_bridge.py", TailscaleBridgeProtocol.generatePcBridgePythonScript()))
                    Toast.makeText(this@ToolHubActivity, "已复制脚本源码：在电脑保存为 yumao_pc_bridge.py 运行即可", Toast.LENGTH_LONG).show()
                }
            },
        )
        bodyCol.addView(scriptCard)
    }

    private fun renderDispatchLedgerPage(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val policy = YumaoPrefs.schedulePolicy(this)
        val todayStats = db.summarizeDispatchLogs(days = 1)
        val weekStats = db.summarizeDispatchLogs(days = 7)
        val usageToday = db.summarizeDays(1).firstOrNull()

        // Card 0: Flexible Rule-Driven Orchestrator Policy & Custom Task Sources
        val policyCard = ClaudeTheme.makeCard(this, dark)
        policyCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "调度核规则、每日时段与自定义任务源"))
        policyCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "「主动说话」只是通知外壳；真正由下方规则决定什么时候调集什么任务（用户与 Gemini 【调度设定】/【任务源】均可改）。",
                12f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )

        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        DispatchIntensityMode.entries.forEachIndexed { idx, mode ->
            val act = mode == policy.intensityMode
            val b = ClaudeTheme.makeStoneButton(this, dark, mode.label).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                if (act) {
                    background = ClaudeTheme.buttonBackground(this@ToolHubActivity, ClaudeTheme.primaryCtaFill(dark), ClaudeTheme.primaryCtaPressed(dark))
                    setTextColor(ClaudeTheme.primaryCtaInk(dark))
                }
                setOnClickListener {
                    if (!act) {
                        YumaoPrefs.saveSchedulePolicy(this@ToolHubActivity, policy.copy(intensityMode = mode))
                        Toast.makeText(this@ToolHubActivity, "已切至 ${mode.label}", Toast.LENGTH_SHORT).show()
                        render()
                    }
                }
            }
            modeRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < DispatchIntensityMode.entries.lastIndex) marginEnd = dp(5)
            })
        }
        policyCard.addView(modeRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val slotSummary = "上午主攻 ${policy.morningStart}:00-${policy.morningEnd}:00 · 午间缓冲 ${policy.morningEnd}-${policy.afternoonStart} · 午后交替 ${policy.afternoonStart}:00-${policy.afternoonEnd}:00 · 晚间封账 ${policy.eveningSettleStart}:00-${policy.sleepStart}:00"
        policyCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this, dark, "00", "每日时段轨道设定",
                slotSummary,
                "修改",
            ) { showEditScheduleHoursDialog(policy) },
        )
        policyCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        val ebbSw = Switch(this).apply {
            text = "艾宾浩斯到期错题复习（1/3/7天 自动进调集池）"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            isChecked = policy.ebbinghausEnabled
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setPadding(0, dp(6), 0, dp(4))
            setOnCheckedChangeListener { _, c ->
                YumaoPrefs.saveSchedulePolicy(this@ToolHubActivity, YumaoPrefs.schedulePolicy(this@ToolHubActivity).copy(ebbinghausEnabled = c))
            }
        }
        policyCard.addView(ebbSw)
        val dtSw = Switch(this).apply {
            text = "Tailscale 电脑在线时自动置顶 DeepTutor 同步题"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            isChecked = policy.boostDeepTutorWhenOnline
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setPadding(0, dp(2), 0, dp(4))
            setOnCheckedChangeListener { _, c ->
                YumaoPrefs.saveSchedulePolicy(this@ToolHubActivity, YumaoPrefs.schedulePolicy(this@ToolHubActivity).copy(boostDeepTutorWhenOnline = c))
            }
        }
        policyCard.addView(dtSw)
        val gemSw = Switch(this).apply {
            text = "允许 Gemini 回复用【调度设定】动态调整规则"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            isChecked = policy.allowGeminiOverride
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setPadding(0, dp(2), 0, dp(8))
            setOnCheckedChangeListener { _, c ->
                YumaoPrefs.saveSchedulePolicy(this@ToolHubActivity, YumaoPrefs.schedulePolicy(this@ToolHubActivity).copy(allowGeminiOverride = c))
            }
        }
        policyCard.addView(gemSw)

        val customList = db.listCustomTaskSources(onlyEnabled = false)
        policyCard.addView(ClaudeTheme.makeEyebrow(this, dark, "固定任务源 / 学习 App 打卡池 (${customList.size} 项)").apply { setPadding(0, dp(4), 0, dp(4)) })
        if (customList.isEmpty()) {
            policyCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂未添加固定任务源（可点下方新增每日刷题/App 打卡，或让 Gemini 发【任务源】）。", 12f).apply { setPadding(0, 0, 0, dp(8)) })
        } else {
            val todayStr = YumaoDb.todayKey(now)
            customList.forEach { t ->
                val doneToday = t.lastCompletedDay == todayStr
                val appTxt = if (t.targetAppLabel.isNotBlank()) " · App:${t.targetAppLabel}" else ""
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, dp(4))
                }
                row.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "**${t.title}** (${t.targetMin}m · ${t.preferredTrack.label}$appTxt)\n起手：${t.firstStep}",
                        12.5f,
                    ),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
                )
                row.addView(
                    ClaudeTheme.makeGhostChip(this, dark, if (doneToday) "✓今日已完" else "打卡完成") {
                        if (!doneToday) {
                            db.markCustomTaskCompletedToday(t.id, todayStr)
                            db.logDispatchEvent("custom_recurring", t.title, DispatchOutcome.COMPLETED, durationSec = t.targetMin * 60, verdictText = "手动打卡完成")
                            Toast.makeText(this@ToolHubActivity, "今日已打卡：${t.title}", Toast.LENGTH_SHORT).show()
                            render()
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) },
                )
                row.addView(
                    ClaudeTheme.makeGhostChip(this, dark, "删") {
                        db.deleteCustomTaskSource(t.id)
                        render()
                    },
                )
                policyCard.addView(row)
            }
        }
        val customBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        customBtnRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "＋ 新增固定任务/学习App").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { showAddCustomTaskDialog() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        customBtnRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "复制Gemini设定模板").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    val sample = "【调度设定】模式=AB | 上午=8-11 | 午后=14-17 | 晚间=21 | 艾宾浩斯=开 | DeepTutor置顶=开\n【任务源】标题=每日15m刷粉笔 | 起手=打开题本做5道资料分析 | 时长=15 | 时段=午后 | 应用=粉笔"
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚调度定制模板", sample))
                    Toast.makeText(this@ToolHubActivity, "已复制【调度设定】与【任务源】模板，可发给 Gemini 修改后分享回来", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f),
        )
        policyCard.addView(
            customBtnRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) },
        )
        bodyCol.addView(policyCard)

        // Card 0.5: V8.1 Defensive Verification Lock (Dual Quota Modes × Dual Pace × 10m Evidence)
        val defCard = ClaudeTheme.makeCard(this, dark)
        val defPolicy = YumaoPrefs.defensiveLockPolicy(this)
        val defDecision = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        defCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "防御性验收锁 & 10m 证据中心"))
        defCard.addView(
            ClaudeTheme.makePillBadge(
                this,
                dark,
                "${defDecision.statusBadge} · ${defDecision.reason}",
                if (defDecision.shouldKeepLocked) ClaudeTheme.warnAmber() else ClaudeTheme.okGreen(),
            ).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) }
            },
        )
        defCard.addView(
            Switch(this).apply {
                text = "启用默认防御性验收锁（学习段默认锁 · 未过线继续锁）"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = ClaudeTheme.thickBodyTypeface()
                isChecked = defPolicy.enabled
                setTextColor(ClaudeTheme.inkPrimary(dark))
                setPadding(0, dp(2), 0, dp(8))
                setOnCheckedChangeListener { _, checked ->
                    val next = defPolicy.copy(enabled = checked)
                    YumaoPrefs.saveDefensiveLockPolicy(this@ToolHubActivity, next)
                    if (checked) {
                        EntertainmentFreezeController.enforceDefensiveLockIfNeeded(this@ToolHubActivity, "policy_toggle")
                    }
                    render()
                }
            },
        )

        val qRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        DefensiveQuotaMode.entries.forEachIndexed { idx, qm ->
            val act = qm == defPolicy.quotaMode
            val targetStr = if (qm == DefensiveQuotaMode.DAILY_FLAT) "(${defPolicy.dailyTargetUnits}格)" else "(${defPolicy.amTargetUnits}+${defPolicy.pmTargetUnits}格)"
            val b = ClaudeTheme.makeStoneButton(this, dark, "${qm.label}$targetStr").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                if (act) {
                    background = ClaudeTheme.buttonBackground(this@ToolHubActivity, ClaudeTheme.primaryCtaFill(dark), ClaudeTheme.primaryCtaPressed(dark))
                    setTextColor(ClaudeTheme.primaryCtaInk(dark))
                }
                setOnClickListener {
                    if (!act) {
                        YumaoPrefs.saveDefensiveLockPolicy(this@ToolHubActivity, defPolicy.copy(quotaMode = qm))
                        render()
                    }
                }
            }
            qRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx == 0) marginEnd = dp(6)
            })
        }
        defCard.addView(qRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        VerificationPaceMode.entries.forEachIndexed { idx, pmMode ->
            val act = pmMode == defPolicy.paceMode
            val b = ClaudeTheme.makeStoneButton(this, dark, pmMode.label).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                if (act) {
                    background = ClaudeTheme.buttonBackground(this@ToolHubActivity, ClaudeTheme.primaryCtaFill(dark), ClaudeTheme.primaryCtaPressed(dark))
                    setTextColor(ClaudeTheme.primaryCtaInk(dark))
                }
                setOnClickListener {
                    if (!act) {
                        YumaoPrefs.saveDefensiveLockPolicy(this@ToolHubActivity, defPolicy.copy(paceMode = pmMode))
                        render()
                    }
                }
            }
            pRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx == 0) marginEnd = dp(6)
            })
        }
        defCard.addView(pRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val defBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        defBtnRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "📸 交 10m 截图/交流验收").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { startActivity(Intent(this@ToolHubActivity, VerificationSubmitActivity::class.java)) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        defBtnRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🔑 生活刚需限时(3-5m)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { MicroPassSheetHelper.showDialog(this@ToolHubActivity) { render() } }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f),
        )
        defCard.addView(defBtnRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val defSubRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        defSubRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "⚙ 改保底格数 (${defPolicy.dailyTargetUnits} / ${defPolicy.amTargetUnits}+${defPolicy.pmTargetUnits})") {
                showEditDefensiveQuotasDialog(defPolicy)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        defSubRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "🛟 急事 15m 豁免(1次/日)") {
                if (YumaoPrefs.activateTodayEmergencyExempt(this@ToolHubActivity, minutes = 15)) {
                    EntertainmentFreezeController.unfreezeAllForRecovery(this@ToolHubActivity, "emergency_exempt_15m") { _, m ->
                        main.post { Toast.makeText(this@ToolHubActivity, "已启 15m 急事豁免：$m", Toast.LENGTH_LONG).show(); render() }
                    }
                } else {
                    Toast.makeText(this@ToolHubActivity, "今日急事豁免次数已用完（防破堤规则每日限 1 次）", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        defCard.addView(defSubRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val todayUnits = db.listVerificationUnits(days = 1, limit = 8)
        if (todayUnits.isNotEmpty()) {
            val tFmt = SimpleDateFormat("HH:mm", Locale.US)
            defCard.addView(ClaudeTheme.makeEyebrow(this, dark, "今日已提交 10m 验收记录 (${todayUnits.size} 单位)").apply { setPadding(0, dp(2), 0, dp(4)) })
            todayUnits.forEach { u ->
                val icon = if (u.screenshotHash.isNotEmpty()) "📸" else "✍️"
                defCard.addView(
                    ClaudeTheme.makeMutedText(
                        this,
                        dark,
                        "• ${tFmt.format(Date(u.createdAt))} $icon [${u.period.uppercase()}] ${u.noteText.take(36)} (+${u.bankAwardMin}m)",
                        12f,
                    ).apply { setPadding(0, dp(2), 0, dp(2)) },
                )
            }
        }
        bodyCol.addView(defCard)

        // Card 1: Upcoming Schedule & Live Dispatch Control
        val schedCard = ClaudeTheme.makeCard(this, dark)
        schedCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "主动排程与锁机调度控制台"))
        val nextPushAt = YumaoPrefs.nextProactivePopupWallMs(this)
        val lockEndAt = YumaoPrefs.microBlockEndWallMs(this)
        val refreezeAt = YumaoPrefs.tempUnfreezeUntilWallMs(this)
        val pausedUntil = YumaoPrefs.pushPausedUntilWallMs(this)

        schedCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this, dark, "01", "下次主动推面闹钟",
                if (pausedUntil > now) "已手动静音暂停：${DispatchLedgerAnalytics.formatUpcomingCountdown(pausedUntil, now)}" else "按当前节奏窗自动调度弹窗与功能台",
                DispatchLedgerAnalytics.formatUpcomingCountdown(nextPushAt, now),
            ) {
                RefreezeAlarmReceiver.scheduleNextProactivePopup(this)
                Toast.makeText(this, "已重新计算并布防下一轮推面时间", Toast.LENGTH_SHORT).show()
                render()
            },
        )
        schedCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        schedCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this, dark, "02", "当前专注锁机状态",
                if (lockEndAt > now) "目标：${YumaoPrefs.microBlockLabel(this)}（点击直接回到锁机页）" else "当前无运行中锁机（点击立刻开 15m 锁机）",
                if (lockEndAt > now) DispatchLedgerAnalytics.formatUpcomingCountdown(lockEndAt, now) else "空闲",
            ) {
                startActivity(
                    Intent(this, FocusLockActivity::class.java).apply {
                        if (lockEndAt <= now) {
                            putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, 15)
                        }
                    },
                )
            },
        )
        schedCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        schedCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this, dark, "03", "放风窗口自动复冻",
                if (refreezeAt > now) "当前放风：${YumaoPrefs.activeBreakLabel(this)}（点击提前收兵冻结）" else "当前娱乐黑名单处于受控压制状态",
                if (refreezeAt > now) DispatchLedgerAnalytics.formatUpcomingCountdown(refreezeAt, now) else "已冻结",
            ) {
                if (refreezeAt > now) {
                    YumaoPrefs.setTempUnfreezeUntilWallMs(this, 0L)
                    RefreezeAlarmReceiver.cancelRefreezeAlarm(this)
                    EntertainmentFreezeController.freezeBlacklist(this, "dispatch_console_early_refreeze") { _, m ->
                        main.post { Toast.makeText(this@ToolHubActivity, m, Toast.LENGTH_SHORT).show(); render() }
                    }
                } else {
                    Toast.makeText(this, "当前无需复冻", Toast.LENGTH_SHORT).show()
                }
            },
        )

        val ctrlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ctrlRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "立刻进 15m 锁机").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    startActivity(
                        Intent(this@ToolHubActivity, FocusLockActivity::class.java).apply {
                            putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, 15)
                        },
                    )
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        val isPaused = pausedUntil > now
        ctrlRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, if (isPaused) "恢复自动推面" else "暂停推面 2h").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    if (isPaused) {
                        YumaoPrefs.setPushPausedUntilWallMs(this@ToolHubActivity, 0L)
                        Toast.makeText(this@ToolHubActivity, "已恢复自动推面", Toast.LENGTH_SHORT).show()
                    } else {
                        YumaoPrefs.setPushPausedUntilWallMs(this@ToolHubActivity, System.currentTimeMillis() + 2 * 3600_000L)
                        Toast.makeText(this@ToolHubActivity, "已暂停自动推面 2 小时（重要手触发仍可用）", Toast.LENGTH_SHORT).show()
                    }
                    render()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f),
        )
        schedCard.addView(
            ctrlRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(10) },
        )
        bodyCol.addView(schedCard)

        // Card 2: Today vs 7-Day Dispatch & Time Telemetry
        val metricCard = ClaudeTheme.makeCard(this, dark)
        metricCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "调度效率与时间统计总览"))
        val usageLine = usageToday?.toBriefLine() ?: "今日尚无分 App 时长（需开启使用情况访问）"
        metricCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "**今日调度**：触发 ${todayStats.totalDispatched} 次 · 履约率 **${todayStats.fulfillmentRatePct}%**（完成 ${todayStats.completedCount} / 进锁 ${todayStats.lockedInCount} / 延后 ${todayStats.snoozedCount} / 逃逸 ${todayStats.escapedCount}）\n" +
                    "**今日时间**：专注锁机完工 **${todayStats.totalFocusMin}m** · 放风兑付 ${todayStats.totalBreakSpentMin}m · 金库净变化 **${if (todayStats.netBankDeltaMin >= 0) "+" else ""}${todayStats.netBankDeltaMin}m** · 平均响应 ${todayStats.avgResponseSec}s\n" +
                    "**今日设备用时**：$usageLine\n" +
                    "**近 7 日累计**：总调度 ${weekStats.totalDispatched} 次 · 履约率 ${weekStats.fulfillmentRatePct}% · 锁机累计 ${weekStats.totalFocusMin}m · 净存款 ${if (weekStats.netBankDeltaMin >= 0) "+" else ""}${weekStats.netBankDeltaMin}m",
                13.5f,
            ),
        )
        bodyCol.addView(metricCard)

        // Card 3: Filterable Dispatch History Ledger
        val logCard = ClaudeTheme.makeCard(this, dark)
        logCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "调度与裁决流水账（近 7 日）"))
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("all" to "全部记录", "good" to "完成/锁机", "miss" to "延后/逃逸/罚扣").forEachIndexed { idx, (code, lbl) ->
            val act = dispatchFilterMode == code
            val btn = ClaudeTheme.makeStoneButton(this, dark, lbl).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(6), dp(6), dp(6), dp(6))
                if (act) {
                    background = ClaudeTheme.buttonBackground(this@ToolHubActivity, ClaudeTheme.primaryCtaFill(dark), ClaudeTheme.primaryCtaPressed(dark))
                    setTextColor(ClaudeTheme.primaryCtaInk(dark))
                }
                setOnClickListener {
                    if (!act) {
                        dispatchFilterMode = code
                        render()
                    }
                }
            }
            filterRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < 2) marginEnd = dp(6)
            })
        }
        logCard.addView(
            filterRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) },
        )

        val rawLogs = db.listDispatchLogs(limit = 80, days = 7)
        val filteredLogs = when (dispatchFilterMode) {
            "good" -> rawLogs.filter { it.outcome == DispatchOutcome.COMPLETED || it.outcome == DispatchOutcome.LOCKED_IN }
            "miss" -> rawLogs.filter { it.outcome == DispatchOutcome.SNOOZED || it.outcome == DispatchOutcome.ESCAPED || it.outcome == DispatchOutcome.PENALIZED }
            else -> rawLogs
        }
        if (filteredLogs.isEmpty()) {
            logCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无匹配的调度记录；开局锁机、接住弹窗或进行现场裁决后会自动写入。"))
        } else {
            val timeFmt = SimpleDateFormat("MM-dd HH:mm", Locale.US)
            filteredLogs.take(40).forEachIndexed { idx, row ->
                if (idx > 0) logCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
                val durStr = if (row.durationSec > 0) " · ${row.durationSec}s" else ""
                val deltaStr = when {
                    row.bankDeltaMin > 0 -> " · +${row.bankDeltaMin}m存款"
                    row.bankDeltaMin < 0 -> " · ${row.bankDeltaMin}m存款"
                    else -> ""
                }
                val ts = timeFmt.format(Date(row.createdAt))
                logCard.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "**[$ts · ${row.outcome.label}]** ${row.target} (`${row.channel}$durStr$deltaStr`)\n${row.verdictText.take(90)}",
                        12.5f,
                    ).apply { setPadding(0, dp(6), 0, dp(6)) },
                )
            }
        }
        bodyCol.addView(logCard)
    }

    private fun renderStatsPage(dark: Boolean, dp: (Int) -> Int) {
        val hasPerm = UsageStatsCollector.hasUsageStatsAccess(this)
        if (!hasPerm) {
            val permCard = ClaudeTheme.makeCard(this, dark)
            permCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "尚未开启【使用情况访问权限】"))
            permCard.addView(ClaudeTheme.makeBodyText(this, dark, "开启后语锚可精准记录各 App 分钟数并供 AI 放风审批查账。", 13.5f).apply { setPadding(0, 0, 0, dp(10)) })
            permCard.addView(ClaudeTheme.makeTerracottaButton(this, "去系统设置开启使用情况访问").apply {
                setOnClickListener { UsageStatsCollector.openUsageAccessSettings(this@ToolHubActivity) }
            })
            bodyCol.addView(permCard)
            return
        }

        val actionCard = ClaudeTheme.makeCard(this, dark)
        actionCard.addView(ClaudeTheme.makeTerracottaButton(this, "🔄 立即深度采集近 7 日统计与 24h 节律").apply {
            setOnClickListener {
                UsageStatsCollector.refreshAsyncIfStale(this@ToolHubActivity, maxAgeMs = 0L) {
                    main.post { Toast.makeText(this@ToolHubActivity, "已刷新多日统计与节律指标", Toast.LENGTH_SHORT).show(); render() }
                }
            }
        })
        actionCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📅 查看调度记录、锁机履约与放风收支统计 ›").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener { currentPage = PAGE_DISPATCH; render() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(8) },
        )
        bodyCol.addView(actionCard)

        val db = YumaoDb.get(this)
        val summaries = db.summarizeDays(30)
        if (summaries.isEmpty()) {
            bodyCol.addView(ClaudeTheme.makeCard(this, dark).apply {
                addView(ClaudeTheme.makeMutedText(this@ToolHubActivity, dark, "暂无统计记录，请点击上方按钮采集一次。"))
            })
            return
        }

        val today = summaries.first()
        val targetMin = GovernanceRules.resolveInt(db.rulesMap(), GovernanceRules.KEY_DAILY_STUDY_TARGET_MIN, 390)
        val headCard = ClaudeTheme.makeCard(this, dark)
        headCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "今日 4 栏总账与节律深度 (${today.day})"))
        val spanNote = if (today.firstActiveHhmm.isNotBlank()) "活跃跨度 ${today.firstActiveHhmm}～${today.lastActiveHhmm} ｜ " else ""
        headCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "${today.toBriefLine()}\n• 宽松目标进度：${today.coreInvestedMin} / ${targetMin}m（≈6.5h）\n• ${spanNote}最长连续正事块：${today.longestStudyBlockMin}m",
                14f,
            ),
        )
        bodyCol.addView(headCard)

        val hourlyCard = ClaudeTheme.makeCard(this, dark)
        hourlyCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "24 小时分时段热力条 (█ 正事+AI / ▓ 灰区)"))
        hourlyCard.addView(
            ClaudeTheme.makeMutedText(this, dark, UsageModels.formatHourlyTimeline(today), 12f).apply {
                typeface = ClaudeTheme.monoBoldTypeface()
            },
        )
        bodyCol.addView(hourlyCard)

        val appCard = ClaudeTheme.makeCard(this, dark)
        appCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "分 App 精细用时明细 (${today.topApps.size} 项)"))
        today.topApps.forEachIndexed { idx, app ->
            if (idx > 0) appCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            val hitStr = if (app.launchesOrHits > 0) " · 打开${app.launchesOrHits}次" else ""
            val exStr = if (app.exemptedMin > 0) " (含豁免${app.exemptedMin}m)" else ""
            appCard.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    dark,
                    "**[${app.bucket.label}] ${app.appLabel}**：${app.foregroundMin}m$exStr$hitStr (`${app.pkg}`)",
                    13f,
                ).apply { setPadding(0, dp(6), 0, dp(6)) },
            )
        }
        bodyCol.addView(appCard)

        val histCard = ClaudeTheme.makeCard(this, dark)
        histCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "长期趋势档案（近 ${summaries.size} 天）"))
        histCard.addView(
            ClaudeTheme.makeMutedText(this, dark, db.buildLongTermStatsSummary(30), 12.5f)
                .apply { setPadding(0, 0, 0, dp(8)) },
        )
        summaries.take(14).forEach { s ->
            histCard.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    dark,
                    "• **${s.day}**：${s.toBriefLine()} (最长${s.longestStudyBlockMin}m)",
                    12.5f,
                ).apply { setPadding(0, dp(3), 0, dp(3)) },
            )
        }
        bodyCol.addView(histCard)
    }

    private fun renderCampaignsPage(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val active = db.activeCampaign()
        val all = db.listCampaigns()

        val editCard = ClaudeTheme.makeCard(this, dark)
        editCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "当前激活战役：${active.name}"))
        val nameEt = ClaudeTheme.makeEditText(this, dark, "战役名称").apply { setText(active.name) }
        val goalEt = ClaudeTheme.makeEditText(this, dark, "长期北极星目标").apply { setText(active.parentGoal) }
        val dateEt = ClaudeTheme.makeEditText(this, dark, "硬死线日期 yyyy-MM-dd").apply { setText(active.deadlineDate) }
        val taskEt = ClaudeTheme.makeEditText(this, dark, "当前3日死任务").apply { setText(active.task3dTitle) }
        val unitEt = ClaudeTheme.makeEditText(this, dark, "计量单位（如 题 / 页 / 份）").apply { setText(active.unitLabel) }
        val doneEt = ClaudeTheme.makeEditText(this, dark, "已完成数量").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(active.doneUnits.toString())
        }
        val targetEt = ClaudeTheme.makeEditText(this, dark, "3日目标总量").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(active.targetUnits.toString())
        }
        val dead72Et = ClaudeTheme.makeEditText(this, dark, "72h 最近生活/考务死线").apply { setText(active.nearestDeadline) }
        val nextEt = ClaudeTheme.makeEditText(this, dark, "明日第 1 个 15m 物理起手动作").apply { setText(active.tomorrowFirstStep) }

        listOf(nameEt, goalEt, dateEt, taskEt, unitEt, doneEt, targetEt, dead72Et, nextEt).forEach { et ->
            editCard.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        editCard.addView(ClaudeTheme.makeTerracottaButton(this, "保存当前战役修改").apply {
            setOnClickListener {
                db.upsertCampaign(
                    active.copy(
                        name = nameEt.text.toString().trim().ifBlank { active.name },
                        parentGoal = goalEt.text.toString().trim(),
                        deadlineDate = dateEt.text.toString().trim(),
                        task3dTitle = taskEt.text.toString().trim(),
                        unitLabel = unitEt.text.toString().trim().ifBlank { "题" },
                        doneUnits = doneEt.text.toString().toIntOrNull() ?: active.doneUnits,
                        targetUnits = targetEt.text.toString().toIntOrNull() ?: active.targetUnits,
                        nearestDeadline = dead72Et.text.toString().trim(),
                        tomorrowFirstStep = nextEt.text.toString().trim(),
                    ),
                    makeActive = true,
                )
                Toast.makeText(this@ToolHubActivity, "已保存战役规划", Toast.LENGTH_SHORT).show()
                render()
            }
        })
        bodyCol.addView(editCard)

        val switchCard = ClaudeTheme.makeCard(this, dark)
        switchCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "全部战役列表与切换（${all.size}）"))
        all.forEach { c ->
            val label = "${if (c.isActive) "✓ [激活] " else "○ "}${c.name} (${c.doneUnits}/${c.targetUnits}${c.unitLabel})"
            switchCard.addView(
                ClaudeTheme.makeStoneButton(this, dark, label).apply {
                    setOnClickListener {
                        db.setActiveCampaign(c.id)
                        render()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) },
            )
        }
        switchCard.addView(ClaudeTheme.makeInkButton(this, dark, "+ 新建一条战役槽（求职/上班/备考）").apply {
            setOnClickListener { showCreateCampaignDialog(dark, dp) }
        })
        bodyCol.addView(switchCard)
    }

    private fun showCreateCampaignDialog(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(6)) }
        val nameEt = ClaudeTheme.makeEditText(this, dark, "战役名称（如：Java/测试求职冲刺）")
        val dateEt = ClaudeTheme.makeEditText(this, dark, "目标日期 yyyy-MM-dd")
        val unitEt = ClaudeTheme.makeEditText(this, dark, "单位（默认 题 / 份）")
        val taskEt = ClaudeTheme.makeEditText(this, dark, "3日死任务")
        listOf(nameEt, dateEt, unitEt, taskEt).forEach { et ->
            box.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        AlertDialog.Builder(this)
            .setTitle("新建战役槽")
            .setView(box)
            .setPositiveButton("创建并激活") { _, _ ->
                val n = nameEt.text.toString().trim()
                if (n.isEmpty()) return@setPositiveButton
                val cur = db.activeCampaign()
                db.upsertCampaign(
                    CampaignRow(
                        id = "camp_${System.currentTimeMillis().toString(36)}",
                        parentGoal = n,
                        name = n,
                        deadlineDate = dateEt.text.toString().trim(),
                        unitLabel = unitEt.text.toString().trim().ifBlank { "份" },
                        energyMode = cur.energyMode,
                        task3dTitle = taskEt.text.toString().trim().ifBlank { "$n 起步块" },
                        targetUnits = 20,
                        doneUnits = 0,
                        nearestDeadline = "",
                        tomorrowFirstStep = "",
                        lastPlanDay = YumaoDb.todayKey(),
                        lastReviewDay = "",
                        isActive = true,
                        updatedAt = System.currentTimeMillis(),
                    ),
                    makeActive = true,
                )
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun renderRulesPage(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val rules = db.listRules()
        val card = ClaudeTheme.makeCard(this, dark)
        card.addView(ClaudeTheme.makeSectionTitle(this, dark, "生效中的治理条例（AI 可在安全护栏内动态调参）"))
        card.addView(ClaudeTheme.makeMutedText(this, dark, "宪法底线永久写死不可改：Gemini/微信/支付宝/浏览器/网盘/相机永久免冻；无障碍与防卸载永久禁用；单次放风绝对上限 45m。", 12f).apply { setPadding(0, 0, 0, dp(10)) })
        rules.forEachIndexed { idx, r ->
            if (idx > 0) card.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            val boundNote = if (r.minBound != null && r.maxBound != null) " [护栏 ${r.minBound}..${r.maxBound}]" else ""
            card.addView(
                ClaudeTheme.makeActionRowItem(
                    this,
                    dark,
                    "${r.key} = ${r.valueStr}$boundNote",
                    "${r.description} · 最近调整：${r.updatedBy} (${r.updateReason})",
                    "修改",
                ) {
                    val et = ClaudeTheme.makeEditText(this, dark, "新值").apply { setText(r.valueStr) }
                    AlertDialog.Builder(this)
                        .setTitle("调整条例：${r.key}")
                        .setMessage(r.description + boundNote)
                        .setView(et)
                        .setPositiveButton("保存") { _, _ ->
                            val (ok, msg) = db.updateRuleWithAudit(r.key, et.text.toString(), "user", "总库手动调整")
                            Toast.makeText(this@ToolHubActivity, msg, Toast.LENGTH_SHORT).show()
                            if (ok) render()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                },
            )
        }
        bodyCol.addView(card)

        val auditCard = ClaudeTheme.makeCard(this, dark)
        auditCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "动态条例修改审计日志"))
        val logs = db.listRuleAuditLogs(20)
        if (logs.isEmpty()) {
            auditCard.addView(ClaudeTheme.makeMutedText(this, dark, "尚无修改记录（AI 或你修改过任何规则后都会完整记录在此）。"))
        } else {
            val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.US)
            logs.forEach { a ->
                auditCard.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "• ${fmt.format(Date(a.createdAt))} [${a.actor}] `${a.ruleKey}`: `${a.oldValue}` → `${a.newValue}` (${a.reason})",
                        12.5f,
                    ).apply { setPadding(0, dp(4), 0, dp(4)) },
                )
            }
        }
        bodyCol.addView(auditCard)
    }

    private fun renderLockQuizPage(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val gateCard = ClaudeTheme.makeCard(this, dark)
        gateCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "纯本地 10 题硬门禁解锁（无审批唯一通路）"))
        gateCard.addView(ClaudeTheme.makeMutedText(this, dark, "为防半夜发呆破功，主页不放秒解冻。需答对 10 题且每题强制 3 秒防盲点冷却，通关后解冻并定死闹钟复冻。", 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
        gateCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "进入 10 题硬门禁解锁纯娱乐").apply {
                setOnClickListener { startActivity(Intent(this@ToolHubActivity, QuizGateActivity::class.java)) }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        gateCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📥 导入外部 JSON / 纯文本题库 (当前共 ${db.quizBankCount()} 题)").apply {
                setOnClickListener { showQuizImportDialog(dark, dp) }
            },
        )
        bodyCol.addView(gateCard)

        fun confirmRecoveryPhrase(title: String, msg: String, onConfirmed: () -> Unit) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(6)) }
            val et = ClaudeTheme.makeEditText(this, dark, "请输入「确认恢复」四个字")
            box.addView(et)
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setView(box)
                .setPositiveButton("确定执行") { _, _ ->
                    if (et.text.toString().trim() == "确认恢复") {
                        onConfirmed()
                    } else {
                        Toast.makeText(this@ToolHubActivity, "口令未匹配（防冲动拦截），保持当前保护态", Toast.LENGTH_SHORT).show()
                        render()
                    }
                }
                .setNegativeButton("取消") { _, _ -> render() }
                .show()
        }

        val shCard = ClaudeTheme.makeCard(this, dark)
        shCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Shizuku 纯娱乐静默冻结控制"))
        val sw = Switch(this).apply {
            text = "开启纯娱乐黑名单系统级灰显挂起"
            setTextColor(ClaudeTheme.inkPrimary(dark))
            isChecked = YumaoPrefs.shizukuFreezeEnabled(this@ToolHubActivity)
            setOnCheckedChangeListener { buttonView, on ->
                if (on) {
                    YumaoPrefs.setShizukuFreezeEnabled(this@ToolHubActivity, true)
                    EntertainmentFreezeController.freezeBlacklist(this@ToolHubActivity, "switch_on") { _, m ->
                        main.post { Toast.makeText(this@ToolHubActivity, m, Toast.LENGTH_SHORT).show(); render() }
                    }
                } else {
                    buttonView.isChecked = true
                    confirmRecoveryPhrase(
                        "关闭纯娱乐总冻结？",
                        "为防半夜冲动 4 秒关闭，请输入「确认恢复」以关闭冻结开关并恢复软件。",
                    ) {
                        YumaoPrefs.setShizukuFreezeEnabled(this@ToolHubActivity, false)
                        EntertainmentFreezeController.unfreezeAllForRecovery(this@ToolHubActivity, "switch_off") { _, m ->
                            main.post { Toast.makeText(this@ToolHubActivity, m, Toast.LENGTH_SHORT).show(); render() }
                        }
                    }
                }
            }
        }
        shCard.addView(sw, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        shCard.addView(ClaudeTheme.makeMutedText(this, dark, "最近执行状态：${EntertainmentFreezeController.lastStatus}", 12f).apply { setPadding(0, 0, 0, dp(10)) })

        shCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "勾选纯娱乐黑名单（当前 ${YumaoPrefs.blacklistPackages(this).size} 个）").apply {
                setOnClickListener {
                    val before = YumaoPrefs.blacklistPackages(this@ToolHubActivity)
                    showPackageMultiPicker(
                        title = "勾选需冻结的纯娱乐软件（保护名单自动剔除）",
                        currentSelected = before,
                        filterOutProtected = true,
                    ) { sel ->
                        val removed = before.filterNot { it in sel }
                        YumaoPrefs.setBlacklistPackages(this@ToolHubActivity, sel)
                        if (removed.isNotEmpty()) {
                            EntertainmentFreezeController.unsuspendSpecificPackages(this@ToolHubActivity, removed, "blacklist_unchecked")
                        }
                        EntertainmentFreezeController.freezeBlacklist(this@ToolHubActivity, "blacklist_edited")
                        render()
                    }
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        shCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "勾选正事学习工具统计与免冻 (${YumaoPrefs.studyToolPackages(this).size} 个)").apply {
                setOnClickListener {
                    showPackageMultiPicker(
                        title = "正事工具列表（计入 L1 正事投入并受保护，可在锁机页一键打开）",
                        currentSelected = YumaoPrefs.studyToolPackages(this@ToolHubActivity),
                        filterOutProtected = false,
                    ) { sel ->
                        YumaoPrefs.setStudyToolPackages(this@ToolHubActivity, sel)
                        render()
                    }
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        shCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "勾选半刚需受控灰名单（闲鱼/淘宝等 · 默认冻，支持 3/5m 办事通行证，当前 ${YumaoPrefs.controlledUtilityPackages(this).size} 个）").apply {
                setOnClickListener {
                    val before = YumaoPrefs.controlledUtilityPackages(this@ToolHubActivity)
                    showPackageMultiPicker(
                        title = "受控半刚需灰名单（平时同黑名单冻结，但支持免费 3/5m 办事通行证）",
                        currentSelected = before,
                        filterOutProtected = true,
                    ) { sel ->
                        val removed = before.filterNot { it in sel }
                        YumaoPrefs.setControlledUtilityPackages(this@ToolHubActivity, sel)
                        if (removed.isNotEmpty()) {
                            EntertainmentFreezeController.unsuspendSpecificPackages(this@ToolHubActivity, removed, "utility_unchecked")
                        }
                        EntertainmentFreezeController.freezeBlacklist(this@ToolHubActivity, "utility_edited")
                        render()
                    }
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        shCard.addView(
            ClaudeTheme.makeInkButton(this, dark, "🔓 应急兜底：解除全部应用冻结").apply {
                setOnClickListener {
                    confirmRecoveryPhrase(
                        "确定解除全部系统挂起？",
                        "若只因误冻可先在黑名单取消勾选；如确需全量解除，请输入「确认恢复」四个字。",
                    ) {
                        EntertainmentFreezeController.unfreezeAllForRecovery(this@ToolHubActivity, "hub_recovery") { _, m ->
                            main.post { Toast.makeText(this@ToolHubActivity, m, Toast.LENGTH_LONG).show(); render() }
                        }
                    }
                }
            },
        )
        bodyCol.addView(shCard)
    }

    private fun showQuizImportDialog(dark: Boolean, dp: (Int) -> Int) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(6)) }
        val bankEt = ClaudeTheme.makeEditText(this, dark, "题库名称（如：资料分析错题集）")
        val contentEt = ClaudeTheme.makeEditText(this, dark, "粘贴 JSON（兼容【名称/题目】）或带参考答案的纯文本选择题目…").apply {
            minLines = 5
            val clip = runCatching {
                (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip?.getItemAt(0)?.coerceToText(this@ToolHubActivity)?.toString().orEmpty()
            }.getOrDefault("")
            if (clip.length > 30) setText(clip)
        }
        box.addView(bankEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(contentEt)

        AlertDialog.Builder(this)
            .setTitle("导入纯本地题库")
            .setView(box)
            .setPositiveButton("解析并入库") { _, _ ->
                val outcome = LocalQuizImporter.importQuestions(contentEt.text.toString(), bankEt.text.toString().trim().ifBlank { "用户导入题库" })
                if (outcome.questions.isEmpty()) {
                    Toast.makeText(this, "未解析到有效选择题（需含题干、至少 2 选项与答案字母）", Toast.LENGTH_LONG).show()
                } else {
                    YumaoDb.get(this).upsertQuizQuestions(outcome.bankName, outcome.questions)
                    Toast.makeText(this, "成功导入 ${outcome.questions.size} 题（跳过 ${outcome.skippedCount} 条残缺题）", Toast.LENGTH_LONG).show()
                    render()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun renderMemoryPage(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val topCard = ClaudeTheme.makeCard(this, dark)
        topCard.addView(ClaudeTheme.makeTerracottaButton(this, "📋 复制完整 Obsidian Markdown 日报").apply {
            setOnClickListener {
                val md = db.exportObsidianMarkdown()
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("语锚日报", md))
                Toast.makeText(this@ToolHubActivity, "已复制本日完整账本、明细与口诀到剪贴板", Toast.LENGTH_LONG).show()
            }
        })
        bodyCol.addView(topCard)

        val listCard = ClaudeTheme.makeCard(this, dark)
        val items = db.listMemories(limit = 50)
        listCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "记忆、碎片、口诀与放风审批流 (${items.size})"))
        if (items.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无记录"))
        } else {
            items.forEachIndexed { idx, m ->
                if (idx > 0) listCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
                val stateTag = if (m.resolved) "✓ 已结" else "待办"
                listCard.addView(
                    ClaudeTheme.makeActionRowItem(
                        this,
                        dark,
                        "[${m.kind}] ${m.title}",
                        "${m.day} · $stateTag · ${m.content}",
                        if (m.resolved) "✓" else "结项",
                    ) {
                        if (!m.resolved) {
                            db.resolveMemory(m.id)
                            render()
                        }
                    },
                )
            }
        }
        bodyCol.addView(listCard)
    }

    private fun renderApiPage(dark: Boolean, dp: (Int) -> Int) {
        val card = ClaudeTheme.makeCard(this, dark)
        card.addView(ClaudeTheme.makeSectionTitle(this, dark, "快速选择服务商模板"))
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val urlEt = ClaudeTheme.makeEditText(this, dark, "Base URL (如 https://api.deepseek.com/v1)").apply { setText(YumaoPrefs.apiBaseUrl(this@ToolHubActivity)) }
        val keyEt = ClaudeTheme.makeEditText(this, dark, "API Key (sk-...)").apply { setText(YumaoPrefs.apiKey(this@ToolHubActivity)) }
        val modelEt = ClaudeTheme.makeEditText(this, dark, "模型 ID (如 deepseek-chat / gemini-2.5-flash)").apply { setText(YumaoPrefs.apiModel(this@ToolHubActivity)) }

        ApiProviderPresets.PRESETS.forEach { p ->
            presetRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "${p.name} · ${p.defaultModel}").apply {
                    setOnClickListener {
                        urlEt.setText(p.baseUrl)
                        modelEt.setText(p.defaultModel)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) },
            )
        }
        card.addView(presetRow)
        card.addView(urlEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        card.addView(keyEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        card.addView(modelEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "保存配置").apply {
                setOnClickListener {
                    YumaoPrefs.saveApiConfig(this@ToolHubActivity, urlEt.text.toString(), keyEt.text.toString(), modelEt.text.toString())
                    Toast.makeText(this@ToolHubActivity, "已保存 API 配置", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        btnRow.addView(
            ClaudeTheme.makeInkButton(this, dark, "拉取可选模型").apply {
                setOnClickListener {
                    val u = urlEt.text.toString().trim()
                    val k = keyEt.text.toString().trim()
                    if (k.isBlank()) {
                        Toast.makeText(this@ToolHubActivity, "请先填写 API Key", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    YumaoPrefs.saveApiConfig(this@ToolHubActivity, u, k, modelEt.text.toString())
                    Toast.makeText(this@ToolHubActivity, "正在异步拉取模型列表…", Toast.LENGTH_SHORT).show()
                    YumaoApiAgent.fetchModelsAsync(this@ToolHubActivity, u, k) { ok, list, msg ->
                        main.post {
                            if (!ok || list.isEmpty()) {
                                Toast.makeText(this@ToolHubActivity, msg, Toast.LENGTH_LONG).show()
                            } else {
                                AlertDialog.Builder(this@ToolHubActivity)
                                    .setTitle("选择模型 (${list.size} 个)")
                                    .setItems(list.toTypedArray()) { _, which ->
                                        val picked = list[which]
                                        modelEt.setText(picked)
                                        YumaoPrefs.saveApiConfig(this@ToolHubActivity, u, k, picked)
                                        Toast.makeText(this@ToolHubActivity, "已切换模型：$picked", Toast.LENGTH_SHORT).show()
                                    }
                                    .show()
                            }
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        card.addView(btnRow)
        bodyCol.addView(card)

        val nightCard = ClaudeTheme.makeCard(this, dark)
        val nightSw = Switch(this).apply {
            text = "每晚 21:30 推送温和复盘与 72h 排雷通知"
            setTextColor(ClaudeTheme.inkPrimary(dark))
            isChecked = YumaoPrefs.nightReminderEnabled(this@ToolHubActivity)
            setOnCheckedChangeListener { _, on ->
                YumaoPrefs.setNightReminderEnabled(this@ToolHubActivity, on)
                RefreezeAlarmReceiver.scheduleNextNightReminder(this@ToolHubActivity)
            }
        }
        nightCard.addView(nightSw)
        bodyCol.addView(nightCard)
    }

    private fun renderRealTasksPage(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val addCard = ClaudeTheme.makeCard(this, dark)
        addCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "3 秒极速捕获现实生活事务"))
        addCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "输入一句话（如“明天下午3点陪家人去医院复诊”或“周五前缴清社保”），系统自动识别节点并拆好 2 分钟最小物理起手动作。",
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )
        val quickEt = ClaudeTheme.makeEditText(this, dark, "例：明天下午3点去医院复诊 / 周五17点核对报名公告")
        addCard.addView(
            quickEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )
        addCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "+ 锁定死线并生成 2 分钟起手").apply {
                setOnClickListener {
                    val raw = quickEt.text.toString().trim()
                    if (raw.isEmpty()) {
                        Toast.makeText(this@ToolHubActivity, "请先写一句要办的事", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val row = db.addRealWorldTask(raw)
                    Toast.makeText(this@ToolHubActivity, "已登记[${row.dueLabel}]｜起手：${row.firstStep.take(20)}", Toast.LENGTH_LONG).show()
                    render()
                }
            },
        )
        bodyCol.addView(addCard)

        val list = db.listOpenRealTasks(30)
        if (list.isEmpty()) {
            val emptyCard = ClaudeTheme.makeCard(this, dark)
            emptyCard.addView(ClaudeTheme.makeBodyText(this, dark, "当前无积压现实事务。有口头约定的就医/缴费/买菜时间点，随手花 3 秒记下来防爆雷。", 13.5f))
            bodyCol.addView(emptyCard)
            return
        }

        val now = System.currentTimeMillis()
        for (task in list) {
            val card = ClaudeTheme.makeCard(this, dark)
            val tag = RealWorldTaskEngine.formatUrgencyTag(task, now)
            val deferBadge = if (task.deferCount > 0) " · 已拖${task.deferCount}次" else ""
            card.addView(
                ClaudeTheme.makePillBadge(
                    this,
                    dark,
                    "$tag · ${task.dueLabel}$deferBadge",
                    if (RealWorldTaskEngine.isThreeStrikeZombie(task) || tag == "已超期") ClaudeTheme.terracotta() else ClaudeTheme.warnAmber(),
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(6) }
                },
            )
            card.addView(ClaudeTheme.makeSectionTitle(this, dark, task.title))
            card.addView(
                ClaudeTheme.makeBodyText(this, dark, "2分钟起手：${task.firstStep}", 13f).apply {
                    setPadding(0, 0, 0, dp(10))
                },
            )
            val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(
                ClaudeTheme.makeTerracottaButton(this, "启动 15m").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        MicroBlockService.startOrResume(this@ToolHubActivity, 15, "现实事：${task.title.take(16)}")
                        Toast.makeText(this@ToolHubActivity, "已开启 15m 专注：先做「${task.firstStep.take(18)}」", Toast.LENGTH_LONG).show()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = dp(6) },
            )
            btnRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "办完").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        db.completeRealWorldTask(task.id, "在雷达页手动核销办完")
                        Toast.makeText(this@ToolHubActivity, "已销账", Toast.LENGTH_SHORT).show()
                        render()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(6) },
            )
            btnRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "放弃").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        db.dropRealWorldTask(task.id, "雷达页战略止损")
                        Toast.makeText(this@ToolHubActivity, "已释放", Toast.LENGTH_SHORT).show()
                        render()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f),
            )
            card.addView(btnRow)
            bodyCol.addView(card)
        }
    }

    private fun showPackageMultiPicker(
        title: String,
        currentSelected: List<String>,
        filterOutProtected: Boolean,
        onSave: (List<String>) -> Unit,
    ) {
        val pm = packageManager
        val installed = EntertainmentFreezeController.listInstalledThirdPartyPackages(this)
            .filter { pkg -> !filterOutProtected || !ProtectedAppPolicy.isConstitutionalProtected(pkg, packageName) }
        val pool = (installed + currentSelected).distinct()
            .filter { pkg -> !filterOutProtected || !ProtectedAppPolicy.isConstitutionalProtected(pkg, packageName) }
            .sorted()

        val labels = pool.map { pkg ->
            val name = runCatching {
                val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                else @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
            "$name ($pkg)"
        }.toTypedArray()

        val checked = BooleanArray(pool.size) { pool[it] in currentSelected }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("保存") { _, _ ->
                val out = pool.filterIndexed { index, _ -> checked[index] }
                onSave(out)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showEditDefensiveQuotasDialog(cur: DefensiveLockPolicy) {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "调整防御性验收锁保底格数与通行证",
            subtitle = "每个单位代表 1 次 10 分钟编写/交流/截图验收",
        ) { col, dialog ->
            val dailyEt = ClaudeTheme.makeEditText(this, dark, "全日保底格数 (1-12，默认 2)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.dailyTargetUnits.toString())
            }
            val amEt = ClaudeTheme.makeEditText(this, dark, "上午防线格数 (1-8，默认 3)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.amTargetUnits.toString())
            }
            val pmEt = ClaudeTheme.makeEditText(this, dark, "午后防线格数 (1-8，默认 3)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.pmTargetUnits.toString())
            }
            val passEt = ClaudeTheme.makeEditText(this, dark, "每日免费办事通行证次数 (1-8，默认 3)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.microPassDailyQuota.toString())
            }
            listOf(dailyEt, amEt, pmEt, passEt).forEach {
                col.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "保存验收锁设定").apply {
                    setOnClickListener {
                        val next = cur.copy(
                            dailyTargetUnits = dailyEt.text.toString().toIntOrNull() ?: cur.dailyTargetUnits,
                            amTargetUnits = amEt.text.toString().toIntOrNull() ?: cur.amTargetUnits,
                            pmTargetUnits = pmEt.text.toString().toIntOrNull() ?: cur.pmTargetUnits,
                            microPassDailyQuota = passEt.text.toString().toIntOrNull() ?: cur.microPassDailyQuota,
                        ).normalized()
                        YumaoPrefs.saveDefensiveLockPolicy(this@ToolHubActivity, next)
                        dialog.dismiss()
                        Toast.makeText(this@ToolHubActivity, "已保存防御性验收锁配置", Toast.LENGTH_SHORT).show()
                        render()
                    }
                },
            )
        }.show()
    }

    private fun showEditScheduleHoursDialog(cur: SchedulePolicy) {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "自定义每日时段轨道",
            subtitle = "降压默认 8-11 与 14-17；可按你当天状态随时微调",
        ) { col, dialog ->
            val msEt = ClaudeTheme.makeEditText(this, dark, "上午开始 (默认 8)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.morningStart.toString())
            }
            val meEt = ClaudeTheme.makeEditText(this, dark, "上午结束 (默认 11)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.morningEnd.toString())
            }
            val asEt = ClaudeTheme.makeEditText(this, dark, "午后开始 (默认 14)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.afternoonStart.toString())
            }
            val aeEt = ClaudeTheme.makeEditText(this, dark, "午后结束 (默认 17)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.afternoonEnd.toString())
            }
            val evEt = ClaudeTheme.makeEditText(this, dark, "晚间封账起始 (默认 21)").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.eveningSettleStart.toString())
            }
            listOf(msEt, meEt, asEt, aeEt, evEt).forEach {
                col.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "保存时段轨道").apply {
                    setOnClickListener {
                        val next = cur.copy(
                            morningStart = msEt.text.toString().toIntOrNull() ?: cur.morningStart,
                            morningEnd = meEt.text.toString().toIntOrNull() ?: cur.morningEnd,
                            afternoonStart = asEt.text.toString().toIntOrNull() ?: cur.afternoonStart,
                            afternoonEnd = aeEt.text.toString().toIntOrNull() ?: cur.afternoonEnd,
                            eveningSettleStart = evEt.text.toString().toIntOrNull() ?: cur.eveningSettleStart,
                        ).normalized()
                        YumaoPrefs.saveSchedulePolicy(this@ToolHubActivity, next)
                        dialog.dismiss()
                        Toast.makeText(this@ToolHubActivity, "已保存：${next.morningStart}-${next.morningEnd} / ${next.afternoonStart}-${next.afternoonEnd}", Toast.LENGTH_SHORT).show()
                        render()
                    }
                },
            )
        }.show()
    }

    private fun showAddCustomTaskDialog() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        var pickedTrack = TimeSlotTrack.MIXED_REVIEW_REAL
        var pickedPkg = ""
        var pickedLabel = ""

        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "新增固定任务源 / 学习 App 打卡",
            subtitle = "加入后每日对应时段将由调度核自动调集到你面前",
        ) { col, dialog ->
            val titleEt = ClaudeTheme.makeEditText(this, dark, "任务名称（如：资料分析速算练习 / Anki 词卡）")
            val stepEt = ClaudeTheme.makeEditText(this, dark, "2 分钟物理起手动作（如：打开错题本重做前3题）")
            val minEt = ClaudeTheme.makeEditText(this, dark, "单次锁机分钟数（默认 15）").apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText("15")
            }
            col.addView(titleEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            col.addView(stepEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            col.addView(minEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val trkRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val trkOptions = listOf(
                TimeSlotTrack.CAMPAIGN_SPRINT to "上午攻坚",
                TimeSlotTrack.MIXED_REVIEW_REAL to "午后交替",
                TimeSlotTrack.EVENING_CLEANUP to "傍晚补漏",
            )
            val trkBtns = ArrayList<Pair<TimeSlotTrack, Button>>()
            fun styleTracks() {
                trkBtns.forEach { (tr, btn) ->
                    val act = tr == pickedTrack
                    btn.background = ClaudeTheme.buttonBackground(this, if (act) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.softPillColor(dark), ClaudeTheme.rippleTintColor(dark))
                    btn.setTextColor(if (act) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
                }
            }
            trkOptions.forEachIndexed { idx, (tr, lbl) ->
                val b = ClaudeTheme.makeStoneButton(this, dark, lbl).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setOnClickListener { pickedTrack = tr; styleTracks() }
                }
                trkBtns.add(tr to b)
                trkRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < trkOptions.lastIndex) marginEnd = dp(6)
                })
            }
            styleTracks()
            col.addView(trkRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val appBtn = ClaudeTheme.makeStoneButton(this, dark, "可选：绑定要自动打开的学习 App（点此选择）").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }
            appBtn.setOnClickListener {
                val pm = packageManager
                val pkgs = EntertainmentFreezeController.listInstalledThirdPartyPackages(this).sorted()
                val labels = pkgs.map { pkg ->
                    val name = runCatching {
                        val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                        else @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
                        pm.getApplicationLabel(ai).toString()
                    }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
                    "$name ($pkg)" to name
                }
                AlertDialog.Builder(this)
                    .setTitle("选择关联学习 App")
                    .setItems(labels.map { it.first }.toTypedArray()) { _, which ->
                        pickedPkg = pkgs[which]
                        pickedLabel = labels[which].second
                        appBtn.text = "已绑定：$pickedLabel（点击重选）"
                    }
                    .setNegativeButton("不绑定", null)
                    .show()
            }
            col.addView(appBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "加入固定任务源").apply {
                    setOnClickListener {
                        val t = titleEt.text.toString().trim()
                        if (t.length < 2) {
                            Toast.makeText(this@ToolHubActivity, "请填写任务名称", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        val step = stepEt.text.toString().trim().ifBlank { t }
                        val dur = minEt.text.toString().toIntOrNull()?.coerceIn(5, 60) ?: 15
                        YumaoDb.get(this@ToolHubActivity).upsertCustomTaskSource(
                            CustomRecurringTask(
                                id = "usr_${System.currentTimeMillis().toString(36)}",
                                title = t,
                                firstStep = step,
                                targetMin = dur,
                                preferredTrack = pickedTrack,
                                targetAppPkg = pickedPkg,
                                targetAppLabel = pickedLabel,
                                enabled = true,
                            ),
                        )
                        dialog.dismiss()
                        Toast.makeText(this@ToolHubActivity, "已加入调集池：$t", Toast.LENGTH_SHORT).show()
                        render()
                    }
                },
            )
        }.show()
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_HOME = "home"
        const val PAGE_GEMINI_LIVE = "gemini_live"
        const val PAGE_BRIDGE = "tailscale_bridge"
        const val PAGE_DISPATCH = "dispatch_ledger"
        const val PAGE_STATS = "stats"
        const val PAGE_REAL_TASKS = "real_tasks"
        const val PAGE_CAMPAIGNS = "campaigns"
        const val PAGE_RULES = "rules"
        const val PAGE_LOCK_QUIZ = "lock_quiz"
        const val PAGE_MEMORY = "memory"
        const val PAGE_API = "api"
    }
}
