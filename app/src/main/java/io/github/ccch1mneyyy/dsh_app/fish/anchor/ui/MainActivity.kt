package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
import android.app.Activity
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
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AssembledTaskPackage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchActionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OrchestrationContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OrchestrationPlan
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskOrchestratorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ProactivePushRouter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * V7 Clean Chat-First Cockpit (DSH Go inspired):
 * - Single slim header bar: Campaign + D-X | EnergyMode 1-tap switch | single `🧰 总库` entry.
 * - Optional slim live timer banner when a 15/20m micro-block or temporary break is active.
 * - Full-height clean conversation stream with transparent AI tool-call execution badges.
 * - Bottom composer + 3 low-friction chips (`进 Gemini/Live`, `催命哨`, `导入/记碎片`).
 * - ZERO instant entertainment unfreeze button on the home screen.
 */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())

    private lateinit var campaignTitleTv: TextView
    private lateinit var energyPillTv: TextView
    private lateinit var timerBannerTv: TextView
    private lateinit var anchorSummaryTv: TextView
    private lateinit var commandSlotBadgeTv: TextView
    private lateinit var commandBodyTv: TextView
    private lateinit var commandRunBtn: Button
    private lateinit var commandAltBtn: TextView
    private var latestPlan: OrchestrationPlan? = null
    private var showingAlternateTask = false
    private var anchorExpanded = false
    private lateinit var chatScroll: ScrollView
    private lateinit var chatContainer: LinearLayout
    private lateinit var inputEt: EditText
    private lateinit var sendBtn: Button
    private var inFlight = false
    private var clipDialogShowing = false
    private var entryVerdictCheckedThisCreate = false
    private var verdictDialogShowing = false
    private var incomingShareHandledThisTurn = false
    private var appliedThemeSig = ""
    private var lastChatRenderedCount = -1
    private var timerBannerBreathing = false

    private val timerUiTicker = object : Runnable {
        override fun run() {
            refreshTimerBanner()
            main.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)
        requestNotificationPermissionIfNeeded()
        RefreezeAlarmReceiver.scheduleNextNightReminder(this)
        if (YumaoPrefs.nextProactivePopupWallMs(this) <= System.currentTimeMillis()) {
            RefreezeAlarmReceiver.scheduleNextProactivePopup(this)
        }
        AnchorGuardianService.startIfEnabled(this)
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ClaudeTheme.bgColor(dark))
        }

        // 1. Minimal Monochrome Header Bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(16), dp(10))
        }
        campaignTitleTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = ClaudeTheme.serifDisplayTypeface()
            letterSpacing = -0.02f
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setOnClickListener {
                startActivity(Intent(this@MainActivity, ToolHubActivity::class.java).apply {
                    putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_CAMPAIGNS)
                })
            }
        }
        header.addView(campaignTitleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        energyPillTv = ClaudeTheme.makeGhostChip(this, dark, "● 正常冲刺") {
            cycleEnergyMode()
        }
        header.addView(
            energyPillTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            },
        )

        val eyeChip = ClaudeTheme.makeGhostChip(this, dark, "护眼") {
            ClaudeTheme.showEyeThemeSheet(this@MainActivity)
        }
        header.addView(
            eyeChip,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            },
        )

        val hubBtn = ClaudeTheme.makeGhostChip(this, dark, "总库") {
            startActivity(Intent(this@MainActivity, ToolHubActivity::class.java))
        }
        header.addView(hubBtn)
        root.addView(header)

        // 2. Inset Active Session / Break Timer Chip
        timerBannerTv = TextView(this).apply {
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.monoBoldTypeface()
            setTextColor(ClaudeTheme.signalAccent())
            background = ClaudeTheme.badgeDrawable(this@MainActivity, ClaudeTheme.signalAccent(), dark)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            MotionKit.attachSpringPress(this, 0.985f)
            setOnClickListener {
                if (YumaoPrefs.microBlockEndWallMs(this@MainActivity) > System.currentTimeMillis()) {
                    startActivity(Intent(this@MainActivity, FocusLockActivity::class.java))
                } else {
                    showTimerActionsDialog()
                }
            }
            setOnLongClickListener {
                showTimerActionsDialog()
                true
            }
        }
        root.addView(
            timerBannerTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(2), dp(16), dp(6))
            },
        )

        // 2b. Quiet Borderless Inset Anchor Card
        anchorSummaryTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            setTextColor(ClaudeTheme.inkBody(dark))
            background = ClaudeTheme.softCardDrawable(this@MainActivity, dark, 14)
            setLineSpacing(dp(3).toFloat(), 1.12f)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            MotionKit.attachSpringPress(this, 0.985f)
            setOnClickListener {
                anchorExpanded = !anchorExpanded
                refreshAnchorBar()
            }
        }
        root.addView(
            anchorSummaryTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(2), dp(16), dp(6))
            },
        )

        // 2c. Pinned Rule-Driven Orchestrator Command Deck (Track B / AB Hybrid Anchor)
        val commandDeckCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.cardDrawable(this@MainActivity, dark, 16)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        commandSlotBadgeTv = ClaudeTheme.makeEyebrow(this, dark, "正在按设定排算此刻任务…")
        commandDeckCard.addView(commandSlotBadgeTv)
        commandBodyTv = ClaudeTheme.makeBodyText(this, dark, "", 13f).apply {
            setPadding(0, dp(3), 0, dp(8))
        }
        commandDeckCard.addView(commandBodyTv)

        val cmdActRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        commandRunBtn = ClaudeTheme.makeTerracottaButton(this, "▶ 立即执行").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            setOnClickListener {
                val p = latestPlan ?: buildCurrentOrchestrationPlan()
                val chosen = if (showingAlternateTask) p.alternateTask else p.primaryTask
                executeAssembledTask(chosen, fromSource = "home_command_bar")
            }
        }
        cmdActRow.addView(
            commandRunBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f).apply { marginEnd = dp(6) },
        )
        cmdActRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "🪫 降档破冰") {
                val p = latestPlan ?: buildCurrentOrchestrationPlan()
                executeAssembledTask(p.lowBatteryFallback, fromSource = "home_command_fallback")
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            },
        )
        commandAltBtn = ClaudeTheme.makeGhostChip(this, dark, "↻ 换一单") {
            showingAlternateTask = !showingAlternateTask
            refreshCommandDeck()
        }.apply {
            setOnLongClickListener {
                startActivity(
                    Intent(this@MainActivity, ToolHubActivity::class.java).apply {
                        putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_DISPATCH)
                    },
                )
                true
            }
        }
        cmdActRow.addView(commandAltBtn)
        commandDeckCard.addView(cmdActRow)

        val subToolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(7), 0, 0)
        }
        subToolRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "📸 10m截图/文字验收") {
                startActivity(Intent(this@MainActivity, VerificationSubmitActivity::class.java))
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        subToolRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "🔑 闲鱼办事(3-5m)") {
                MicroPassSheetHelper.showDialog(this@MainActivity) { refreshHeader(); refreshTimerBanner() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        commandDeckCard.addView(subToolRow)

        root.addView(
            commandDeckCard,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), 0, dp(16), dp(8))
            },
        )

        // 3. Airy Editorial Chat Stream
        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(14))
        }
        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(chatContainer)
        }
        root.addView(chatScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // 4. Bottom Ghost Chip Strip + Unified Floating Capsule Composer
        val helperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        helperRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "Gemini Live") {
                startActivity(Intent(this@MainActivity, ToolHubActivity::class.java).apply {
                    putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_GEMINI_LIVE)
                })
            }.apply {
                setOnLongClickListener {
                    val (_, msg) = YumaoApiAgent.copyExternalBriefAndLaunchGemini(this@MainActivity)
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    true
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.05f).apply { marginEnd = dp(8) },
        )
        helperRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "⚡ 裁决 · 锁机") {
                triggerManualActiveVerdict()
            }.apply {
                setOnLongClickListener {
                    showMicroBlockDialog()
                    true
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        helperRow.addView(
            ClaudeTheme.makeGhostChip(this, dark, "速记 · 导入") {
                showImportOrFragmentDialog()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        root.addView(helperRow)

        val capsule = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ClaudeTheme.cardDrawable(this@MainActivity, dark, 24)
            if (!dark) elevation = dp(2).toFloat()
            setPadding(dp(16), dp(6), dp(6), dp(6))
        }
        inputEt = EditText(this).apply {
            hint = "汇报进度、核对用时或申报放风…"
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            background = null
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setHintTextColor(ClaudeTheme.inkMuted(dark))
            maxLines = 4
            setPadding(dp(2), dp(8), dp(8), dp(8))
        }
        capsule.addView(
            inputEt,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        sendBtn = ClaudeTheme.makeTerracottaButton(this, "发送").apply {
            background = ClaudeTheme.buttonBackground(
                this@MainActivity,
                ClaudeTheme.primaryCtaFill(dark),
                ClaudeTheme.primaryCtaPressed(dark),
                radiusDp = 20,
            )
            setTextColor(ClaudeTheme.primaryCtaInk(dark))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { submitComposer() }
        }
        capsule.addView(sendBtn)
        root.addView(
            capsule,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(2), dp(16), dp(14))
            },
        )

        setContentView(root)
        handleIncomingShareIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
            return
        }
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)
        EntertainmentFreezeController.enforceDefensiveLockIfNeeded(this, "main_resume")
        UsageStatsCollector.refreshAsyncIfStale(this) { main.post { refreshHeader() } }
        refreshHeader()
        refreshTimerBanner()
        refreshChatList()
        main.removeCallbacks(timerUiTicker)
        main.post(timerUiTicker)
        val launchedPending = ProactivePushRouter.launchPendingIfAny(this)
        if (!launchedPending) {
            maybeRunEntryVerdictOrResumeLock()
        }
    }

    override fun onPause() {
        main.removeCallbacks(timerUiTicker)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            main.postDelayed({ probeClipboardDirectiveQuietly() }, 150L)
        }
    }

    private fun refreshHeader() {
        val db = YumaoDb.get(this)
        val c = db.activeCampaign()
        val dTag = c.daysRemaining()?.let { "D-$it" } ?: "进行中"
        campaignTitleTv.text = "${c.name} · $dTag"
        val dot = when (c.energyMode) {
            EnergyMode.NORMAL_SPRINT -> "● "
            EnergyMode.LOW_BATTERY -> "○ "
            EnergyMode.ERRAND_WORKDAY -> "◐ "
        }
        energyPillTv.text = "$dot${c.energyMode.label}"
        refreshAnchorBar()
    }

    private fun refreshAnchorBar() {
        val db = YumaoDb.get(this)
        val c = db.activeCampaign()
        val now = System.currentTimeMillis()
        val bankMin = YumaoPrefs.breakBankBalanceMin(this)
        val (shReady, _) = EntertainmentFreezeController.isShizukuReady()
        val guardDot = if (shReady) "● Shizuku" else "○ 伴侣"
        val topReal = RealWorldTaskEngine.pickTopUrgentTask(db.listOpenRealTasks(10), now)
        val realAlert = if (topReal != null && topReal.dueWallMs <= now + 48 * 3600_000L) {
            val tag = RealWorldTaskEngine.formatUrgencyTag(topReal, now)
            "\n● 现实急事 [$tag]：${topReal.title.take(18)} · 起手：${topReal.firstStep.take(18)}"
        } else ""
        val task = c.task3dTitle.ifBlank { "先定今日 1 个 15m 起手动作" }
        val step = c.tomorrowFirstStep.ifBlank { "坐桌前翻开第 1 页并启动 15m 专注" }
        val defLock = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        anchorSummaryTv.text = if (anchorExpanded) {
            "${defLock.statusBadge} · 存款 ${bankMin}m · $guardDot · 进度 ${c.doneUnits}/${c.targetUnits}${c.unitLabel}\n主线：$task\n死线：${c.nearestDeadline.ifBlank { "待补充" }}\n起手：$step$realAlert"
        } else {
            val shortReal = if (realAlert.isNotEmpty()) "\n● 急事：${topReal!!.title.take(16)} (${RealWorldTaskEngine.formatUrgencyTag(topReal, now)})" else ""
            "${defLock.statusBadge} · 存款 ${bankMin}m · $guardDot$shortReal"
        }
        refreshCommandDeck()
    }

    private fun refreshCommandDeck() {
        val plan = buildCurrentOrchestrationPlan()
        latestPlan = plan
        val shown = if (showingAlternateTask) plan.alternateTask else plan.primaryTask
        val policy = YumaoPrefs.schedulePolicy(this)
        commandSlotBadgeTv.text = "🎯 ${plan.activeSlot.label} · ${policy.intensityMode.label} · [${shown.source.shortLabel}]"
        commandBodyTv.text = "**${shown.title}**\n命中：${shown.matchedRuleReason}"
        commandRunBtn.text = if (showingAlternateTask) "▶ 执行备选 (${shown.recommendedMin}m)" else "▶ 执行主单 (${shown.recommendedMin}m)"
        commandAltBtn.text = if (showingAlternateTask) "↺ 回主单" else "↻ 换一单"
    }

    private fun refreshTimerBanner() {
        val now = System.currentTimeMillis()
        val microEnd = YumaoPrefs.microBlockEndWallMs(this)
        val breakEnd = YumaoPrefs.tempUnfreezeUntilWallMs(this)
        val parts = ArrayList<String>()
        if (microEnd > now) {
            val sec = ((microEnd - now) / 1000L).toInt()
            val lbl = YumaoPrefs.microBlockLabel(this).ifBlank { "专注" }
            val ckInt = YumaoPrefs.sessionCheckpointIntervalMin(this)
            val prefix = if (ckInt > 0) "45m 局" else "专注"
            parts.add("● $prefix %02d:%02d  $lbl".format(sec / 60, sec % 60))
        }
        if (breakEnd > now) {
            val sec = ((breakEnd - now) / 1000L).toInt()
            val appLbl = YumaoPrefs.activeBreakLabel(this).ifBlank { "单App" }
            val pur = YumaoPrefs.activeBreakPurpose(this).take(10)
            val purStr = if (pur.isNotBlank()) " · $pur" else ""
            parts.add("● 放风 %02d:%02d  $appLbl$purStr".format(sec / 60, sec % 60))
        }
        if (parts.isEmpty()) {
            timerBannerTv.visibility = View.GONE
            if (timerBannerBreathing) {
                MotionKit.stopPulseBreath(timerBannerTv)
                timerBannerBreathing = false
            }
        } else {
            timerBannerTv.visibility = View.VISIBLE
            timerBannerTv.text = parts.joinToString("   /   ")
            if (!timerBannerBreathing) {
                MotionKit.startPulseBreath(timerBannerTv, minAlpha = 0.72f, periodMs = 1900L)
                timerBannerBreathing = true
            }
        }
    }

    private fun refreshChatList() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val db = YumaoDb.get(this)
        val msgs = db.recentChatMessages(50)
        val shouldAnimate = lastChatRenderedCount != msgs.size
        lastChatRenderedCount = msgs.size
        chatContainer.removeAllViews()

        if (msgs.isEmpty()) {
            val c = db.activeCampaign()
            val welcome = ClaudeTheme.makeCard(this, dark)
            welcome.addView(ClaudeTheme.makeEyebrow(this, dark, "ACTIVE FOCUS · ${c.energyMode.label}"))
            welcome.addView(
                ClaudeTheme.makeDisplayTitle(this, dark, c.task3dTitle.ifBlank { "先定一个极小的 15 分钟起点" }, 19f)
                    .apply { setPadding(0, 0, 0, dp(8)) },
            )
            welcome.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    dark,
                    "72h 死线：${c.nearestDeadline.ifBlank { "待核实" }}\n起手动作：${c.tomorrowFirstStep.ifBlank { "坐桌前翻开第 1 页并开启 15 分钟微块" }}",
                    13.5f,
                ).apply { setPadding(0, 0, 0, dp(14)) },
            )
            val quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val prompts = listOf("查今日用时", "交题打卡", "申报放风")
            prompts.forEachIndexed { idx, p ->
                quickRow.addView(
                    ClaudeTheme.makeGhostChip(this, dark, p) { sendText(p) },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < prompts.lastIndex) marginEnd = dp(8)
                    },
                )
            }
            welcome.addView(quickRow)
            chatContainer.addView(welcome)
            return
        }

        val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
        for (m in msgs) {
            val isUser = m.role == "user"
            if (isUser) {
                val bubbleWrap = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.END
                }
                val bubble = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ClaudeTheme.softCardDrawable(context, dark, 18)
                    setPadding(dp(15), dp(11), dp(15), dp(11))
                }
                bubble.addView(
                    ClaudeTheme.makeBodyText(this, dark, m.content, 14.5f).apply {
                        setTextColor(ClaudeTheme.inkPrimary(dark))
                    },
                )
                bubble.setOnLongClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚消息", m.content))
                    Toast.makeText(this, "已复制本条消息", Toast.LENGTH_SHORT).show()
                    true
                }
                bubbleWrap.addView(
                    bubble,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = dp(48)
                    },
                )
                chatContainer.addView(
                    bubbleWrap,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(14)
                    },
                )
            } else {
                // Assistant message sits cleanly on canvas without heavy border boxes
                val entry = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                }
                val tag = if (m.moodTag.isNotBlank()) " · ${m.moodTag}" else ""
                entry.addView(
                    TextView(this).apply {
                        text = "YUMAO ${timeFmt.format(Date(m.createdAt))}$tag"
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                        typeface = ClaudeTheme.monoBoldTypeface()
                        setTextColor(ClaudeTheme.inkMuted(dark))
                    },
                )
                if (m.toolBadges.isNotEmpty()) {
                    val badgeLine = m.toolBadges.joinToString("  ·  ")
                    entry.addView(
                        TextView(this).apply {
                            text = badgeLine
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                            typeface = ClaudeTheme.monoBoldTypeface()
                            setTextColor(ClaudeTheme.signalAccent())
                            setPadding(0, dp(4), 0, dp(2))
                        },
                    )
                }
                entry.addView(
                    ClaudeTheme.makeBodyText(this, dark, m.content, 14.5f).apply {
                        setPadding(0, dp(5), 0, 0)
                    },
                )
                entry.setOnLongClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚消息", m.content))
                    Toast.makeText(this, "已复制本条消息", Toast.LENGTH_SHORT).show()
                    true
                }
                chatContainer.addView(
                    entry,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(18)
                    },
                )
            }
        }
        if (shouldAnimate && chatContainer.childCount > 0) {
            val startIdx = maxOf(0, chatContainer.childCount - 4)
            val recentViews = (startIdx until chatContainer.childCount).map { chatContainer.getChildAt(it) }
            MotionKit.staggerEnter(recentViews, stepMs = 30L, slideDp = 10)
        }
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun cycleEnergyMode() {
        val db = YumaoDb.get(this)
        val cur = db.activeCampaign().energyMode
        val all = EnergyMode.entries
        val next = all[(all.indexOf(cur) + 1) % all.size]
        db.updateEnergyMode(next)
        refreshHeader()
        Toast.makeText(this, "已切至【${next.label}】：${next.hint}", Toast.LENGTH_LONG).show()
    }

    private fun submitComposer() {
        val txt = inputEt.text.toString().trim()
        if (txt.isEmpty()) return
        inputEt.setText("")
        sendText(txt)
    }

    private fun sendText(txt: String) {
        if (inFlight) {
            Toast.makeText(this, "参谋正在处理上一条消息…", Toast.LENGTH_SHORT).show()
            return
        }
        inFlight = true
        sendBtn.isEnabled = false
        sendBtn.text = "核查中"
        YumaoApiAgent.sendUserMessage(this, txt) { _, _ ->
            main.post {
                inFlight = false
                sendBtn.isEnabled = true
                sendBtn.text = "发送"
                refreshHeader()
                refreshTimerBanner()
                refreshChatList()
            }
        }
        refreshChatList()
    }

    private fun showMicroBlockDialog() {
        val now = System.currentTimeMillis()
        val end = YumaoPrefs.microBlockEndWallMs(this)
        if (end > now) {
            showTimerActionsDialog()
            return
        }
        val db = YumaoDb.get(this)
        val c = db.activeCampaign()
        val defMin = GovernanceRules.resolveInt(db.rulesMap(), GovernanceRules.KEY_MICRO_DEFAULT_MIN, 20)
        val suggest1 = if (c.energyMode == EnergyMode.LOW_BATTERY) 15 else defMin
        val label = c.task3dTitle.ifBlank { c.name }.take(24)
        val bankBal = YumaoPrefs.breakBankBalanceMin(this)
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "专注计时与放风银行",
            subtitle = "当前放风存款余额 ${bankBal}m · 切换屏幕不重置",
        ) { col, dialog ->
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this,
                    dark,
                    "01",
                    "45 分钟结构化专注局",
                    "第 10/20/30 分钟短打点防走神 · 完工入账 +15m",
                ) {
                    dialog.dismiss()
                    showStructuredSession45Dialog(label)
                },
            )
            col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this,
                    dark,
                    "02",
                    "${suggest1} 分钟催命哨微块",
                    "当前精力档「${c.energyMode.label}」· 完工入账 +5m",
                ) {
                    dialog.dismiss()
                    launchFocusLock(suggest1, label, "开启${suggest1}分钟催命哨锁机，目标$label。", autoFreeze = true)
                    refreshTimerBanner()
                },
            )
            col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this,
                    dark,
                    "03",
                    "支取放风存款",
                    if (bankBal >= BreakBankPolicy.MIN_WITHDRAW_MIN) "可支取 ${bankBal}m · 须声明唯一 App 与具体目的" else "需攒满 5m 起兑",
                ) {
                    dialog.dismiss()
                    showWithdrawBreakDialog()
                },
            )
            col.addView(View(this).apply { minimumHeight = dp(6) })
        }.show()
    }

    private fun showStructuredSession45Dialog(defaultGoal: String) {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "45 分钟结构化专注局",
            subtitle = "第 10 / 20 / 30 分钟轻响弹 15 秒打点卡，完工入账 +15m 放风存款",
        ) { col, dialog ->
            val et = ClaudeTheme.makeEditText(this, dark, "这 45 分钟唯一死守目标（如：盘清资料分析2篇+改简历第1段）").apply {
                setText(defaultGoal)
                minLines = 2
            }
            col.addView(
                et,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(12) },
            )
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "开始 45 分钟专注锁机局").apply {
                    setOnClickListener {
                        val goal = et.text.toString().trim().ifBlank { defaultGoal }
                        dialog.dismiss()
                        launchFocusLock(45, goal, "开启45分钟深度锁机局，目标$goal，每10分钟验收一次。", autoFreeze = true)
                        refreshTimerBanner()
                    }
                },
            )
        }.show()
    }

    private fun showWithdrawBreakDialog() {
        val db = YumaoDb.get(this)
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        val rules = db.rulesMap()
        val maxRule = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_MAX_BREAK_MIN, 20).coerceIn(5, 45)
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        if (bal < BreakBankPolicy.MIN_WITHDRAW_MIN) {
            ClaudeTheme.makeBottomSheetDialog(
                this,
                title = "放风存款不足（${bal}m）",
                subtitle = "满 ${BreakBankPolicy.MIN_WITHDRAW_MIN}m 起兑 · 攒够再娱乐",
            ) { col, dialog ->
                col.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "• 完成 1 个 15-20m 微块：+${BreakBankPolicy.REWARD_MICRO_15_20_MIN}m\n• 完成 1 局 45m 结构化专注：+${BreakBankPolicy.REWARD_SESSION_45_MIN}m\n• 通过 1 次随机思考弹窗：+${BreakBankPolicy.REWARD_POPUP_THINK_MIN}m",
                        14f,
                    ).apply { setPadding(0, 0, 0, dp(14)) },
                )
                col.addView(
                    ClaudeTheme.makeTerracottaButton(this, "知道了").apply {
                        setOnClickListener { dialog.dismiss() }
                    },
                )
            }.show()
            return
        }

        val blacklist = YumaoPrefs.blacklistPackages(this)
        if (blacklist.isEmpty()) {
            Toast.makeText(this, "娱乐黑名单为空，无需解冻", Toast.LENGTH_SHORT).show()
            return
        }
        val pm = packageManager
        val appPairs = blacklist.map { pkg ->
            val lbl = runCatching {
                val ai = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                pm.getApplicationLabel(ai).toString()
            }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
            pkg to lbl
        }

        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "单 App 放风申报（余额 ${bal}m）",
            subtitle = "仅解冻选中的 1 个娱乐软件，禁止中途切换其他 App（违约扣 ${BreakBankPolicy.HOP_PENALTY_MIN}m）",
        ) { col, dialog ->
            var selectedIdx = 0
            val appBtn = ClaudeTheme.makeStoneButton(this, dark, "唯一允许 App：${appPairs[0].second}  ›").apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener {
                    ClaudeTheme.makeBottomSheetDialog(this@MainActivity, "选择唯一允许的 App") { pickCol, pickDialog ->
                        appPairs.forEachIndexed { idx, pair ->
                            pickCol.addView(
                                ClaudeTheme.makeIndexedRowItem(
                                    this@MainActivity,
                                    dark,
                                    "%02d".format(idx + 1),
                                    pair.second,
                                    pair.first,
                                    if (idx == selectedIdx) "●" else "›",
                                ) {
                                    selectedIdx = idx
                                    text = "唯一允许 App：${pair.second}  ›"
                                    pickDialog.dismiss()
                                },
                            )
                        }
                    }.show()
                }
            }
            col.addView(
                appBtn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) },
            )

            val purposeEt = ClaudeTheme.makeEditText(this, dark, "具体干什么（例：看1集历史纪录片 / 打1局排位，禁写随便刷）").apply {
                minLines = 2
            }
            col.addView(
                purposeEt,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) },
            )

            val durOptions = listOf(5, 10, 15, 20).filter { it <= minOf(bal, maxRule) }.ifEmpty { listOf(5) }
            var selectedDur = durOptions.last().coerceAtMost(15)
            val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val chipBtns = ArrayList<Pair<Int, Button>>()
            fun styleChips() {
                chipBtns.forEach { (mins, btn) ->
                    val active = mins == selectedDur
                    val fill = if (active) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.softPillColor(dark)
                    val fg = if (active) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark)
                    val stroke = if (active) Color.TRANSPARENT else ClaudeTheme.buttonBorderColor(dark)
                    btn.background = ClaudeTheme.buttonBackground(this@MainActivity, fill, ClaudeTheme.primaryCtaPressed(dark), stroke, 999)
                    btn.setTextColor(fg)
                }
            }
            durOptions.forEachIndexed { idx, mins ->
                val b = ClaudeTheme.makeStoneButton(this, dark, "${mins}m").apply {
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    setOnClickListener {
                        selectedDur = mins
                        styleChips()
                    }
                }
                chipBtns.add(mins to b)
                chipRow.addView(
                    b,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < durOptions.lastIndex) marginEnd = dp(6)
                    },
                )
            }
            styleChips()
            col.addView(
                chipRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(14) },
            )

            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "核验并开启单 App 放风").apply {
                    setOnClickListener {
                        val (pkg, lbl) = appPairs[selectedIdx]
                        val purpose = purposeEt.text.toString().trim()
                        val check = BreakBankPolicy.evaluateWithdrawal(bal, selectedDur, maxRule, pkg, purpose)
                        if (!check.allowed) {
                            Toast.makeText(this@MainActivity, check.reason, Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        YumaoPrefs.setBreakBankBalanceMin(this@MainActivity, check.remainingBankMin)
                        EntertainmentFreezeController.tempUnfreezeSingleAppForMinutes(
                            context = this@MainActivity,
                            targetPkg = pkg,
                            targetLabel = lbl,
                            minutes = check.grantedMin,
                            purpose = purpose,
                        ) { _, statusMsg ->
                            main.post {
                                Toast.makeText(this@MainActivity, statusMsg, Toast.LENGTH_LONG).show()
                                refreshAnchorBar()
                                refreshTimerBanner()
                            }
                        }
                        db.saveMemory(
                            kind = "unlock_gemini",
                            title = "单App放风 ${check.grantedMin}m -> $lbl",
                            content = "目的：$purpose（余 ${check.remainingBankMin}m）",
                        )
                        db.appendChatMessage(
                            role = "assistant",
                            content = "已批准单 App 放风 ${check.grantedMin}m：【$lbl】$purpose（存款余 ${check.remainingBankMin}m；禁止切其他娱乐 App）",
                            toolBadges = listOf("$lbl ${check.grantedMin}m", "余${check.remainingBankMin}m"),
                            moodTag = "单App放风",
                        )
                        db.logDispatchEvent(
                            channel = "break_withdraw",
                            target = "$lbl ${check.grantedMin}m",
                            outcome = DispatchOutcome.COMPLETED,
                            durationSec = check.grantedMin * 60,
                            bankDeltaMin = -check.grantedMin,
                            verdictText = purpose,
                        )
                        refreshAnchorBar(); refreshTimerBanner(); refreshChatList()
                    }
                },
            )
        }.show()
    }

    private fun showTimerActionsDialog() {
        val now = System.currentTimeMillis()
        val microRunning = YumaoPrefs.microBlockEndWallMs(this) > now
        val breakRunning = YumaoPrefs.tempUnfreezeUntilWallMs(this) > now
        if (!microRunning && !breakRunning) return
        val dark = ClaudeTheme.isDark(this)

        ClaudeTheme.makeBottomSheetDialog(this, "管理当前计时") { col, dialog ->
            if (microRunning) {
                col.addView(
                    ClaudeTheme.makeIndexedRowItem(
                        this,
                        dark,
                        "01",
                        "提前结束当前专注计时",
                        "停止后台计时与 10m 打点提醒",
                    ) {
                        dialog.dismiss()
                        MicroBlockService.stop(this)
                        Toast.makeText(this, "已停止专注计时", Toast.LENGTH_SHORT).show()
                        refreshTimerBanner()
                    },
                )
            }
            if (breakRunning) {
                if (microRunning) col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
                col.addView(
                    ClaudeTheme.makeIndexedRowItem(
                        this,
                        dark,
                        "02",
                        "提前收兵并重新冻结娱乐",
                        "立即结束放风，恢复黑名单灰显挂起",
                    ) {
                        dialog.dismiss()
                        YumaoPrefs.setTempUnfreezeUntilWallMs(this, 0L)
                        RefreezeAlarmReceiver.cancelRefreezeAlarm(this)
                        EntertainmentFreezeController.freezeBlacklist(this, "manual_early_refreeze") { _, m ->
                            main.post { Toast.makeText(this@MainActivity, m, Toast.LENGTH_SHORT).show() }
                        }
                        refreshTimerBanner()
                    },
                )
            }
        }.show()
    }

    private fun showImportOrFragmentDialog() {
        val clipText = readClipboardSafely()
        if (clipText.contains("语锚指令")) {
            showImportAndFragmentEditor(clipText)
            return
        }
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "速记与指令核销",
            subtitle = "低心智捕获现实待办或导入外部 Gemini 口令",
        ) { col, dialog ->
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this,
                    dark,
                    "01",
                    "3 秒记 1 件现实事",
                    "自动识别时间节点并拆出 2 分钟物理起手",
                ) {
                    dialog.dismiss()
                    showQuickRealTaskDialog()
                },
            )
            col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this,
                    dark,
                    "02",
                    "粘贴核销 Gemini【语锚指令】",
                    "执行外部对话生成的记账或动作指令",
                ) {
                    dialog.dismiss()
                    showImportAndFragmentEditor(clipText)
                },
            )
            col.addView(ClaudeTheme.makeHairlineDivider(this, dark))
            col.addView(
                ClaudeTheme.makeIndexedRowItem(
                    this,
                    dark,
                    "03",
                    "随手存 1 句碎片",
                    "保留原始线索并自动带入晚间复盘",
                ) {
                    dialog.dismiss()
                    showImportAndFragmentEditor("")
                },
            )
        }.show()
    }

    private fun showQuickRealTaskDialog() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "3 秒记 1 件现实事",
            subtitle = "示例：明天下午3点带爸复诊 / 周五前缴清社保",
        ) { col, dialog ->
            val edit = ClaudeTheme.makeEditText(this, dark, "写一句话，系统自动识别死线并拆出起手动作").apply {
                minLines = 2
            }
            col.addView(
                edit,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(12) },
            )
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "锁定死线并生成 2 分钟起手").apply {
                    setOnClickListener {
                        val raw = edit.text.toString().trim()
                        if (raw.isEmpty()) return@setOnClickListener
                        dialog.dismiss()
                        val row = YumaoDb.get(this@MainActivity).addRealWorldTask(raw)
                        refreshAnchorBar()
                        Toast.makeText(
                            this@MainActivity,
                            "已锁定[${row.dueLabel}] · 起手：${row.firstStep.take(24)}",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            )
        }.show()
    }

    private fun showImportAndFragmentEditor(prefill: String) {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "核销指令 / 存入碎片",
        ) { col, dialog ->
            val edit = ClaudeTheme.makeEditText(this, dark, "粘贴外部 Gemini 回复 /【语锚指令】或输入 1 句碎片…").apply {
                minLines = 3
                if (prefill.isNotEmpty()) setText(prefill)
            }
            col.addView(
                edit,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(12) },
            )
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                ClaudeTheme.makeStoneButton(this, dark, "存为碎片").apply {
                    setOnClickListener {
                        val raw = edit.text.toString().trim()
                        if (raw.isNotEmpty()) {
                            YumaoDb.get(this@MainActivity).saveMemory("fragment", raw.take(32), raw)
                            Toast.makeText(this@MainActivity, "已记入碎片库", Toast.LENGTH_SHORT).show()
                        }
                        dialog.dismiss()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(8) },
            )
            row.addView(
                ClaudeTheme.makeTerracottaButton(this, "核销【语锚指令】").apply {
                    setOnClickListener {
                        val raw = edit.text.toString().trim()
                        val dir = AgentProtocol.parseYumaoDirective(raw)
                        if (dir == null) {
                            Toast.makeText(this@MainActivity, "未检测到【语锚指令】行；如存线索请点左侧「存为碎片」", Toast.LENGTH_LONG).show()
                        } else {
                            dialog.dismiss()
                            val (_, msg, badges) = YumaoApiAgent.executeDirective(this@MainActivity, dir)
                            YumaoDb.get(this@MainActivity).appendChatMessage("assistant", msg, toolBadges = badges, moodTag = "外部核销")
                            refreshHeader(); refreshTimerBanner(); refreshChatList()
                        }
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f),
            )
            col.addView(row)
        }.show()
    }

    private fun probeClipboardDirectiveQuietly() {
        if (clipDialogShowing) return
        val text = readClipboardSafely()
        if (text.isBlank() || !text.contains("语锚指令")) return
        val hash = text.hashCode().toString(16)
        if (hash == YumaoPrefs.lastHandledClipHash(this)) return
        val dir = AgentProtocol.parseYumaoDirective(text) ?: return

        clipDialogShowing = true
        YumaoPrefs.setLastHandledClipHash(this, hash)
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val d = ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "检测到剪贴板【语锚指令】",
            subtitle = "是否交由本机校验核销并记入账本？",
        ) { col, dialog ->
            col.addView(
                ClaudeTheme.makeBodyText(this, dark, dir.rawMatched, 13.5f).apply {
                    background = ClaudeTheme.softCardDrawable(this@MainActivity, dark, 12)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(12) },
            )
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "核销执行").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        val (_, msg, badges) = YumaoApiAgent.executeDirective(this@MainActivity, dir)
                        YumaoDb.get(this@MainActivity).appendChatMessage("assistant", msg, toolBadges = badges, moodTag = "剪贴板核销")
                        refreshHeader(); refreshTimerBanner(); refreshChatList()
                    }
                },
            )
        }
        d.setOnDismissListener { clipDialogShowing = false }
        d.show()
    }

    private fun readClipboardSafely(): String = runCatching {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        if (!cm.hasPrimaryClip()) return ""
        cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty().trim()
    }.getOrDefault("")

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND) return
        val mime = incoming.type.orEmpty()
        if (!mime.startsWith("text/")) return
        val raw = incoming.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (raw.isEmpty()) return
        // Clear action so recreating activity won't re-trigger the same share popup
        incoming.action = Intent.ACTION_VIEW
        incomingShareHandledThisTurn = true

        val parsed = GeminiBridgeParser.parseSharedText(raw)
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val summaryLines = buildString {
            if (parsed.directive != null) {
                append("● 检测到【语锚指令】：${parsed.directive.rawMatched.take(80)}\n")
            }
            if (parsed.queuedPushes.isNotEmpty()) {
                append("● 检测到 ${parsed.queuedPushes.size} 张【推面】活弹窗（入队后将依次推给你）：\n")
                parsed.queuedPushes.take(3).forEach { q ->
                    append("   • [${q.targetShell}] ${q.title}\n")
                }
            }
            if (parsed.extractedRealTasks.isNotEmpty()) {
                append("● 自动提取现实事务：${parsed.extractedRealTasks.joinToString("；")}\n")
            }
            if (parsed.extractedTip.isNotBlank()) {
                append("● 提取避坑口诀：${parsed.extractedTip}\n")
            }
            if (parsed.schedulePatch != null) {
                append("● 检测到【调度设定】调整（时段轨道/推面强度）\n")
            }
            if (parsed.customTasks.isNotEmpty()) {
                append("● 检测到 ${parsed.customTasks.size} 条【任务源】固定打卡\n")
            }
            if (isEmpty()) {
                append("● 纯文本摘要：${parsed.rawSummary.ifBlank { raw.take(64) }}\n")
            }
        }.trim()

        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "收到 Gemini / 外脑分享 · 一键入账",
            subtitle = "自动解析指令、活弹窗队列与现实待办",
        ) { col, dialog ->
            col.addView(
                ClaudeTheme.makeBodyText(this, dark, summaryLines, 13.5f).apply {
                    background = ClaudeTheme.softCardDrawable(this@MainActivity, dark, 14)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(12) },
            )
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "核销指令并入队同步").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        val db = YumaoDb.get(this@MainActivity)
                        val badges = ArrayList<String>()
                        val msgs = ArrayList<String>()

                        if (parsed.directive != null) {
                            val (_, dMsg, dBadges) = YumaoApiAgent.executeDirective(this@MainActivity, parsed.directive)
                            msgs.add(dMsg)
                            badges.addAll(dBadges)
                        }
                        if (parsed.queuedPushes.isNotEmpty()) {
                            val totalQ = YumaoPrefs.enqueueAiPushes(this@MainActivity, parsed.queuedPushes)
                            badges.add("✨ +${parsed.queuedPushes.size}张活弹窗(共${totalQ})")
                            msgs.add("已排入 ${parsed.queuedPushes.size} 张定制弹窗")
                        }
                        parsed.extractedRealTasks.forEach { t ->
                            db.addRealWorldTask(t)
                            badges.add("📌 现实事")
                        }
                        if (parsed.extractedTip.isNotBlank()) {
                            db.saveMemory("mistake_tip", "分享口诀：${parsed.extractedTip.take(24)}", parsed.extractedTip)
                            badges.add("📝 存口诀")
                        }
                        if (parsed.schedulePatch != null) {
                            val curPol = YumaoPrefs.schedulePolicy(this@MainActivity)
                            if (curPol.allowGeminiOverride) {
                                YumaoPrefs.saveSchedulePolicy(this@MainActivity, parsed.schedulePatch.applyTo(curPol))
                                badges.add("📅 已更新调度规则")
                                msgs.add("已按 Gemini 指令更新每日时段与调集设定")
                            }
                        }
                        if (parsed.customTasks.isNotEmpty()) {
                            parsed.customTasks.forEach { t -> db.upsertCustomTaskSource(t) }
                            badges.add("🧩 +${parsed.customTasks.size}固定任务源")
                            msgs.add("已新增 ${parsed.customTasks.size} 条固定任务源进调集池")
                        }
                        if (badges.isEmpty()) {
                            db.saveMemory("fragment", "外脑分享碎片", raw.take(400))
                            badges.add("📝 记入碎片")
                            msgs.add("已作为外脑结论存入长期记忆")
                        }
                        db.appendChatMessage(
                            role = "assistant",
                            content = "📥 已消化外脑分享：${msgs.joinToString("；").ifBlank { parsed.rawSummary }}",
                            toolBadges = badges.distinct(),
                            moodTag = "分享回流",
                        )
                        TailscaleBridgeClient.autoSyncIfEnabled(this@MainActivity)
                        refreshHeader(); refreshTimerBanner(); refreshChatList()
                        Toast.makeText(this@MainActivity, "分享内容已全部核销入库", Toast.LENGTH_LONG).show()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
            col.addView(
                ClaudeTheme.makeStoneButton(this, dark, "仅存为碎片").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        YumaoDb.get(this@MainActivity).saveMemory("fragment", raw.take(28), raw.take(500))
                        Toast.makeText(this@MainActivity, "已存为记忆碎片", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }.show()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7001)
        }
    }

    private fun buildCurrentOrchestrationPlan(): OrchestrationPlan {
        val now = System.currentTimeMillis()
        val db = YumaoDb.get(this)
        val camp = db.activeCampaign()
        val rules = db.rulesMap()
        val policy = YumaoPrefs.schedulePolicy(this)
        val todaySum = db.summarizeDays(1).firstOrNull()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val microEnd = YumaoPrefs.microBlockEndWallMs(this)
        val remMicroMin = if (microEnd > now) ((microEnd - now + 59_999L) / 60_000L).toInt().coerceAtLeast(1) else 0
        val queuedList = YumaoPrefs.queuedAiPushes(this)
        val tsOnline = TailscaleBridgeClient.hasVpnTransport(this) ||
            (now - YumaoPrefs.lastTailscaleOnlineWallMs(this) <= 30 * 60_000L)

        val ctx = OrchestrationContext(
            nowWallMs = now,
            todayKey = YumaoDb.todayKey(now),
            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
            policy = policy,
            rules = rules,
            energyMode = camp.energyMode,
            campaignName = camp.name,
            campaignTask3d = camp.task3dTitle,
            tomorrowFirstStep = camp.tomorrowFirstStep,
            activeMicroBlockRemainingMin = remMicroMin,
            activeMicroBlockLabel = YumaoPrefs.microBlockLabel(this),
            todayCoreMin = todaySum?.coreInvestedMin ?: 0,
            todayGreyMin = todaySum?.effectiveGreyZoneMin ?: 0,
            todayEntMin = todaySum?.entertainmentMin ?: 0,
            breakBankMin = YumaoPrefs.breakBankBalanceMin(this),
            unansweredStreak = YumaoPrefs.unansweredPopupStreak(this),
            eveningSettledToday = YumaoPrefs.lastEveningSettlementDay(this) == YumaoDb.todayKey(now),
            queuedAiPushCount = queuedList.size,
            queuedAiTopTitle = queuedList.firstOrNull()?.title.orEmpty(),
            urgentRealTasks = db.listOpenRealTasks(20),
            dueReviews = db.pickDueReviewCandidates(now, limit = 5),
            customTasks = db.listCustomTaskSources(onlyEnabled = true),
            staleFragments = db.listStaleUnresolvedFragments(48, limit = 5),
            tailscaleOnline = tsOnline,
        )
        return TaskOrchestratorEngine.orchestrate(ctx)
    }

    private fun maybeRunEntryVerdictOrResumeLock() {
        if (verdictDialogShowing || isFinishing) return
        if (incomingShareHandledThisTurn) {
            incomingShareHandledThisTurn = false
            entryVerdictCheckedThisCreate = true
            return
        }
        val now = System.currentTimeMillis()
        val microEnd = YumaoPrefs.microBlockEndWallMs(this)
        if (microEnd > now && !entryVerdictCheckedThisCreate &&
            now - YumaoPrefs.lastAllowedLockExitWallMs(this) > 25_000L
        ) {
            entryVerdictCheckedThisCreate = true
            startActivity(Intent(this, FocusLockActivity::class.java))
            return
        }
        val cooldownPassed = now - YumaoPrefs.lastEntryVerdictWallMs(this) >= 10 * 60_000L
        if (YumaoPrefs.entryVerdictEnabled(this) && (!entryVerdictCheckedThisCreate || cooldownPassed)) {
            entryVerdictCheckedThisCreate = true
            YumaoPrefs.setLastEntryVerdictWallMs(this, now)
            presentActiveVerdict(manual = false)
        } else {
            entryVerdictCheckedThisCreate = true
        }
    }

    private fun triggerManualActiveVerdict() {
        YumaoPrefs.setLastEntryVerdictWallMs(this, System.currentTimeMillis())
        presentActiveVerdict(manual = true)
    }

    private fun presentActiveVerdict(manual: Boolean) {
        if (verdictDialogShowing || isFinishing) return
        val plan = buildCurrentOrchestrationPlan()
        latestPlan = plan
        val task = plan.primaryTask
        val db = YumaoDb.get(this)

        if (manual || plan.shouldForceFullscreenModal) {
            db.logDispatchEvent(
                channel = "opening_verdict",
                target = "${task.source.shortLabel} · ${task.title.take(32)}",
                outcome = DispatchOutcome.DISPATCHED,
                verdictText = task.matchedRuleReason,
            )
            db.appendChatMessage(
                role = "assistant",
                content = "🎯 **主动调集 [${task.source.shortLabel}]**：${task.title}\n📏 **依据**：${task.matchedRuleReason}\n📊 ${plan.evidenceLine}",
                toolBadges = listOf("📋 ${plan.activeSlot.track.label}", task.source.shortLabel),
                moodTag = if (manual) "手动调集" else "规则裁决",
            )
            refreshChatList()
            YumaoVoiceSpeaker.speak(this, task.spokenScript, forceEvenIfQuiet = manual)
            showOrchestratedVerdictSheet(plan, forceSpeak = manual)
        }
    }

    private fun showOrchestratedVerdictSheet(plan: OrchestrationPlan, forceSpeak: Boolean = false) {
        verdictDialogShowing = true
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val primary = plan.primaryTask
        val badgeColor = when (primary.source.name) {
            "REDLINE_INTERCEPT" -> ClaudeTheme.errRed()
            "ACTIVE_LOCK" -> ClaudeTheme.okGreen()
            "EVENING_SETTLE", "EBBINGHAUS_REVIEW" -> ClaudeTheme.signalAccent()
            else -> ClaudeTheme.warnAmber()
        }

        val d = ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "语锚主动调集发令 · ${primary.source.shortLabel}",
            subtitle = plan.evidenceLine,
        ) { col, dialog ->
            col.addView(
                ClaudeTheme.makePillBadge(this, dark, "● ${primary.matchedRuleReason}", badgeColor).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(8) }
                },
            )
            col.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    dark,
                    "**此刻调集任务**：${primary.title}\n**第 1 步物理动作**：${primary.firstStep}\n\n🗣 ${primary.spokenScript}",
                    13.8f,
                ).apply {
                    background = ClaudeTheme.softCardDrawable(this@MainActivity, dark, 14)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) },
            )

            val voiceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            voiceRow.addView(
                ClaudeTheme.makeGhostChip(this, dark, "🔊 播报发令") {
                    YumaoVoiceSpeaker.speak(this@MainActivity, primary.spokenScript, forceEvenIfQuiet = true)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
            )
            val speechChipRef = arrayOfNulls<TextView>(1)
            val toggleChip = ClaudeTheme.makeGhostChip(
                this,
                dark,
                if (YumaoPrefs.voiceBroadcastEnabled(this)) "🎙 语音播报：开" else "🔇 语音播报：关",
            ) {
                val next = !YumaoPrefs.voiceBroadcastEnabled(this@MainActivity)
                YumaoPrefs.setVoiceBroadcastEnabled(this@MainActivity, next)
                speechChipRef[0]?.text = if (next) "🎙 语音播报：开" else "🔇 语音播报：关"
                if (next && forceSpeak) {
                    YumaoVoiceSpeaker.speak(this@MainActivity, primary.spokenScript, forceEvenIfQuiet = true)
                } else if (!next) {
                    YumaoVoiceSpeaker.stop()
                }
            }
            speechChipRef[0] = toggleChip
            voiceRow.addView(toggleChip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            col.addView(
                voiceRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(12) },
            )

            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "▶ 立即执行主单：${primary.title.take(18)} (${primary.recommendedMin}m)").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        executeAssembledTask(primary, fromSource = "verdict_sheet_primary")
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) },
            )

            val quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            quickRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "🪫 ${plan.lowBatteryFallback.title.take(10)}").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setOnClickListener {
                        dialog.dismiss()
                        executeAssembledTask(plan.lowBatteryFallback, fromSource = "verdict_sheet_fallback")
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
            )
            quickRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "↻ ${plan.alternateTask.source.shortLabel}").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setOnClickListener {
                        dialog.dismiss()
                        executeAssembledTask(plan.alternateTask, fromSource = "verdict_sheet_alternate")
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
            )
            quickRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, "⚙ 改设定").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setOnClickListener {
                        dialog.dismiss()
                        startActivity(
                            Intent(this@MainActivity, ToolHubActivity::class.java).apply {
                                putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_DISPATCH)
                            },
                        )
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f),
            )
            col.addView(
                quickRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )

            col.addView(
                ClaudeTheme.makeGhostChip(this, dark, "先留在首页指挥栏（记录一次略过）") {
                    dialog.dismiss()
                    YumaoDb.get(this@MainActivity).logDispatchEvent(
                        channel = "opening_verdict",
                        target = primary.title.take(40),
                        outcome = DispatchOutcome.OVERRIDDEN,
                        verdictText = "用户留在首页指挥栏",
                    )
                }.apply { gravity = Gravity.CENTER },
            )
        }
        d.setOnDismissListener { verdictDialogShowing = false }
        d.show()
    }

    private fun executeAssembledTask(pkg: AssembledTaskPackage, fromSource: String) {
        val db = YumaoDb.get(this)
        when (pkg.actionKind) {
            DispatchActionKind.RESUME_ACTIVE_LOCK -> {
                startActivity(Intent(this, FocusLockActivity::class.java))
            }
            DispatchActionKind.ENTER_FOCUS_LOCK -> {
                launchFocusLock(pkg.recommendedMin, pkg.firstStep, pkg.spokenScript, pkg.autoFreezeEntertainment, pkg.targetRefId)
            }
            DispatchActionKind.LAUNCH_QUIZ_REVIEW -> {
                db.logDispatchEvent(fromSource, pkg.title, DispatchOutcome.LOCKED_IN, verdictText = pkg.matchedRuleReason)
                startActivity(
                    Intent(this, QuizGateActivity::class.java).apply {
                        putExtra(QuizGateActivity.EXTRA_REVIEW_ONLY, true)
                        putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 3)
                    },
                )
            }
            DispatchActionKind.OPEN_DEEPTUTOR_WEB -> {
                db.logDispatchEvent(fromSource, pkg.title, DispatchOutcome.LOCKED_IN, verdictText = pkg.matchedRuleReason)
                val (opened, msg) = TailscaleBridgeClient.openDeepTutorInBrowser(this)
                if (!opened) {
                    Toast.makeText(this, "$msg，已转本地错题复刷", Toast.LENGTH_SHORT).show()
                    startActivity(
                        Intent(this, QuizGateActivity::class.java).apply {
                            putExtra(QuizGateActivity.EXTRA_REVIEW_ONLY, true)
                            putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 3)
                        },
                    )
                }
            }
            DispatchActionKind.OPEN_CUSTOM_APP_LOCK -> {
                db.logDispatchEvent(fromSource, pkg.title, DispatchOutcome.LOCKED_IN, verdictText = pkg.matchedRuleReason)
                YumaoPrefs.setLastAllowedLockExitWallMs(this, System.currentTimeMillis())
                MicroBlockService.startOrResume(this, pkg.recommendedMin, pkg.title)
                val appIntent = if (pkg.targetAppPkg.isNotBlank()) {
                    packageManager.getLaunchIntentForPackage(pkg.targetAppPkg)
                } else null
                if (appIntent != null) {
                    appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { startActivity(appIntent) }
                    Toast.makeText(this, "已开启 ${pkg.recommendedMin}m 锁机计时并打开学习 App", Toast.LENGTH_LONG).show()
                } else {
                    launchFocusLock(pkg.recommendedMin, pkg.firstStep, pkg.spokenScript, pkg.autoFreezeEntertainment, pkg.targetRefId)
                }
            }
            DispatchActionKind.OPEN_GEMINI_BRIEF -> {
                db.logDispatchEvent(fromSource, pkg.title, DispatchOutcome.LOCKED_IN, verdictText = pkg.matchedRuleReason)
                val (_, msg) = YumaoApiAgent.copyExternalBriefAndLaunchGemini(this)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
            DispatchActionKind.OPEN_EVENING_SETTLE -> {
                startActivity(
                    Intent(this, FeaturePushActivity::class.java).apply {
                        putExtra(FeaturePushActivity.EXTRA_STAGE, FeaturePushStage.EVENING_SETTLEMENT.code)
                        putExtra(FeaturePushActivity.EXTRA_TRIGGER_REASON, pkg.matchedRuleReason)
                    },
                )
            }
            DispatchActionKind.CONSUME_AI_PUSH -> {
                ProactivePushRouter.dispatchSmartPush(this)
            }
            DispatchActionKind.RESOLVE_FRAGMENT -> {
                db.logDispatchEvent(fromSource, pkg.title, DispatchOutcome.LOCKED_IN, verdictText = pkg.matchedRuleReason)
                Toast.makeText(this, "请清理这条 48h 未处理碎片：${pkg.firstStep}", Toast.LENGTH_LONG).show()
                startActivity(
                    Intent(this, ToolHubActivity::class.java).apply {
                        putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_MEMORY)
                    },
                )
            }
        }
    }

    private fun launchFocusLock(
        durMin: Int,
        goal: String,
        spokenScript: String,
        autoFreeze: Boolean,
        customTaskId: String = "",
    ) {
        startActivity(
            Intent(this, FocusLockActivity::class.java).apply {
                putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, durMin)
                putExtra(FocusLockActivity.EXTRA_GOAL_LABEL, goal)
                putExtra(FocusLockActivity.EXTRA_VERDICT_SCRIPT, spokenScript)
                putExtra(FocusLockActivity.EXTRA_AUTO_FREEZE, autoFreeze)
                if (customTaskId.isNotBlank()) {
                    putExtra(FocusLockActivity.EXTRA_CUSTOM_TASK_ID, customTaskId)
                }
            },
        )
    }
}
