package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeskAnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardModalKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelAndSlices
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ScreenshotHandoffHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * V10 Porcelain Thick-Card & Liquid-Glass Cockpit (`此刻` | `档案` | `防线` + `⌘ 调度球`):
 * - Zero Emoji: every icon uses unified dual-tone VectorDrawables inside ceramic icon wells.
 * - Tab 1 (`此刻`): 3+1 permission health pill, 3-state slider (`伴航`/`专注`/`静默`), stacked ticket Hero deck
 *   with physical caliper ruler & vermilion needle, and 2x2 Bento thick-card command matrix.
 * - Tab 2 (`档案`): Day/Month/Year stepped distribution chart, 24h color timeline ribbon, entity calendar tiles,
 *   「万世铭」Xuan-paper native Canvas interactive constellation map, and Obsidian dual-channel export.
 * - Tab 3 (`防线`): Constitutional Layer 0 safety guarantee, 3-tier & profile app pickers, guard rules, offline bank.
 */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var currentTab = TAB_NOW
    private var heroTicketIdx = 0
    private var archiveGranularity = GRAN_DAY
    private var selectedCalDayKey = ""
    private var appliedThemeSig = ""
    private var showAllSlicesExpanded = false

    private lateinit var contentCol: LinearLayout
    private val navTabViews = ArrayList<Triple<Int, LinearLayout, TextView>>()
    private val navTabIcons = ArrayList<Pair<Int, ImageView>>()

    private var heroSlotRef: FrameLayout? = null
    private var heroDialRef: ChronoArcDialView? = null
    private var liveWaveRef: LiveWaveformView? = null
    private var liveRingRef: KeepaliveRingView? = null
    private var liveHwTvRef: TextView? = null
    private var liveMinTvRef: TextView? = null
    private var shieldWatchdogTvRef: TextView? = null
    private var nfcBindPending: Boolean = false
    private var nfcAdapter: NfcAdapter? = null

    private val telemetryTicker = object : Runnable {
        override fun run() {
            refreshLiveTelemetryInPlace()
            main.postDelayed(this, 2_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        ClaudeTheme.applyEdgeBars(window, false)
        requestNotificationPermissionIfNeeded()

        AnchorLiveSignalSensor.ensureWatchers(this)
        RefreezeAlarmReceiver.performLogicalRolloverIfNeeded(this)
        RefreezeAlarmReceiver.scheduleNextNightReminder(this)
        RefreezeAlarmReceiver.scheduleNextDayPhaseAlarm(this)
        RefreezeAlarmReceiver.scheduleNextDayWatchdogTick(this)
        if (YumaoPrefs.nextProactivePopupWallMs(this) <= System.currentTimeMillis()) {
            RefreezeAlarmReceiver.scheduleNextProactivePopup(this)
        }
        AnchorGuardianService.startIfEnabled(this)
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)
        selectedCalDayKey = YumaoDb.todayKey()

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val frame = FrameLayout(this).apply {
            background = ClaudeTheme.canvasGradientDrawable()
            clipChildren = false
            clipToPadding = false
        }

        // Scrollable L0 Viewport
        contentCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(14), dp(16), dp(108))
        }
        frame.addView(
            ScrollView(this).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                clipChildren = false
                clipToPadding = false
                addView(contentCol)
            },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        // Bottom Liquid-Glass 3-Tab Pill (`调度` | `防线` | `账本`) + Right Floating `⌘` Orb
        val dockWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(8), dp(16), dp(18))
        }
        val glassDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ClaudeTheme.liquidGlassDrawable(this@MainActivity, 29)
            elevation = dp(8).toFloat()
            clipChildren = false
            clipToPadding = false
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        listOf(
            Triple(TAB_NOW, "调度", R.drawable.ic_v10_now),
            Triple(TAB_SHIELD, "防线", R.drawable.ic_v10_shield),
            Triple(TAB_ARCHIVE, "账本", R.drawable.ic_v10_archive),
        ).forEach { (tabId, label, iconRes) ->
            val tabCell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener {
                    if (currentTab != tabId) {
                        currentTab = tabId
                        renderAll()
                    }
                }
            }
            val iv = ImageView(this).apply { setImageResource(iconRes) }
            val tv = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(0, dp(2), 0, 0)
            }
            tabCell.addView(iv, LinearLayout.LayoutParams(dp(18), dp(18)))
            tabCell.addView(tv)
            navTabViews.add(Triple(tabId, tabCell, tv))
            navTabIcons.add(tabId to iv)
            glassDock.addView(tabCell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        dockWrap.addView(glassDock, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginEnd = dp(10) })

        val cmdOrb = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = ClaudeTheme.liquidGlassDrawable(this@MainActivity, 99)
            elevation = dp(8).toFloat()
            MotionKit.attachSpringPress(this, 0.94f)
            setOnClickListener { showGlobalCommandDrawer() }
        }
        cmdOrb.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.ic_v10_command)
                setColorFilter(ClaudeTheme.inkPrimary(false))
            },
            LinearLayout.LayoutParams(dp(20), dp(20)),
        )
        dockWrap.addView(cmdOrb, LinearLayout.LayoutParams(dp(56), dp(56)))

        frame.addView(
            dockWrap,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            ),
        )

        setContentView(frame)
        handleIncomingShareIntent(intent)
        renderAll()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
        renderAll()
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        WindowOverlayGuard.dismissInterceptOverlays()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
            return
        }
        runCatching {
            val adapter = nfcAdapter ?: NfcAdapter.getDefaultAdapter(this).also { nfcAdapter = it }
            adapter?.enableReaderMode(
                this,
                { tag: Tag? ->
                    val uidHex = tag?.id?.joinToString("") { "%02X".format(it) }.orEmpty()
                    if (uidHex.isEmpty()) return@enableReaderMode
                    main.post { onNfcTagScanned(uidHex) }
                },
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
                null,
            )
        }
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)
        WindowOverlayGuard.showOrUpdateCapsule(this)
        renderAll()
        main.removeCallbacks(telemetryTicker)
        main.postDelayed(telemetryTicker, 2_000L)
    }

    override fun onPause() {
        runCatching { nfcAdapter?.disableReaderMode(this) }
        main.removeCallbacks(telemetryTicker)
        AnchorA11yService.ownUiResumed = false
        super.onPause()
    }

    private fun onNfcTagScanned(uidHex: String) {
        if (nfcBindPending || YumaoPrefs.deskAnchorNfcUid(this).isBlank()) {
            nfcBindPending = false
            YumaoPrefs.setDeskAnchorNfcUid(this, uidHex)
            Toast.makeText(this, "✓ 已绑定书桌 NFC 实体标签 ($uidHex)", Toast.LENGTH_LONG).show()
            renderAll()
            return
        }
        val cfg = DeskAnchorConfig(YumaoPrefs.deskAnchorNfcUid(this), YumaoPrefs.deskAnchorCodeToken(this))
        val dec = ProactiveEscalatorEngine.verifyNfcUnlock(cfg, uidHex)
        if (dec.unlocked) {
            val now = System.currentTimeMillis()
            val day = YumaoDb.todayKey(now)
            YumaoPrefs.clearEscalationState(this, now)
            RefreezeAlarmReceiver.cancelEscalationTick(this)
            YumaoPrefs.addBreakBankMinutes(this, dec.bonusMin)
            YumaoPrefs.addTodayEarnedTokenMin(this, day, dec.bonusMin)
            RefreezeAlarmReceiver.scheduleStillWorkingCheckAlarm(
                this,
                YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "书桌打卡后首步" },
                now,
            )
            renderAll()
        }
        Toast.makeText(this, dec.reason, Toast.LENGTH_LONG).show()
    }

    private fun refreshLiveTelemetryInPlace() {
        val now = System.currentTimeMillis()
        val (hw, eval) = GeminiLiveProbe.resolveLiveEvaluationSync(this, AnchorA11yService.latestFrontPackage, now)
        val liveActive = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera || AnchorA11yService.latestGuidedVisionOverlay
        AnchorA11yService.latestLiveOnline = liveActive
        AnchorA11yService.latestLiveFrameworkState = eval.state
        AnchorA11yService.latestLiveYieldReason = eval.yieldReason

        liveWaveRef?.setLiveActive(liveActive || eval.mediaYieldActiveNow)
        liveRingRef?.let { ring ->
            val lastHb = YumaoPrefs.lastHeartbeatSpokenWallMs(this)
            val secSince = if (lastHb > 0L) ((now - lastHb) / 1000L).toInt() else 18
            ring.setProgress((90 - secSince.mod(90)).coerceIn(0, 90), liveActive)
        }
        liveHwTvRef?.let { tv ->
            val gvTag = when (AnchorA11yService.guidedVisionButtonState) {
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState.ACTIVE_ON -> "视界开"
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState.READY_OFF -> "视界关"
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState.ABSENT -> "待检出"
            }
            val mediaTag = if (hw.playingMediaTitle.isNotBlank()) " · 播《${hw.playingMediaTitle.take(10)}》" else ""
            tv.text = "${eval.state.label} | $gvTag | 麦:${if (hw.effectiveMicOrVoice) "开" else "停"} 屏:${if (hw.effectiveScreenShare) "开" else "停"}$mediaTag"
        }
        liveMinTvRef?.let { tv ->
            val passUntil = YumaoPrefs.tempUnfreezeUntilWallMs(this)
            val microEnd = YumaoPrefs.microBlockEndWallMs(this)
            val display = when {
                passUntil > now -> {
                    val s = ((passUntil - now) / 1000L).toInt()
                    "%02d:%02d".format(s / 60, s % 60)
                }
                microEnd > now -> {
                    val s = ((microEnd - now) / 1000L).toInt()
                    "%02d:%02d".format(s / 60, s % 60)
                }
                else -> {
                    val liveMin = YumaoPrefs.todayLiveOnlineSec(this) / 60
                    "%02d:00".format(liveMin)
                }
            }
            tv.text = display
            heroDialRef?.let { dial ->
                val ch = YumaoPrefs.activeChallengeState(this)
                val codeTxt = ch?.let { "${it.code}·${it.status.label.take(2)}" } ?: "待发挑战码"
                val frac = when {
                    microEnd > now -> {
                        val total = (YumaoPrefs.microBlockDurationMin(this).coerceAtLeast(1) * 60_000f)
                        val left = (microEnd - now).toFloat()
                        ((total - left) / total).coerceIn(0.05f, 1f)
                    }
                    passUntil > now -> 0.85f
                    else -> (YumaoPrefs.todayLiveOnlineSec(this) / 3600f).coerceIn(0.08f, 1f)
                }
                val cap = when {
                    microEnd > now -> "切片中"
                    passUntil > now -> "放风中"
                    else -> "伴航计"
                }
                dial.setState(display, frac, codeTxt, ch?.status ?: ChallengeCodeStatus.CLEAN, cap, animate = false)
            }
        }
        shieldWatchdogTvRef?.let { tv ->
            val wdOn = AnchorA11yService.watchdogAlive
            val frontPkg = AnchorA11yService.latestFrontPackage.orEmpty().ifBlank { "等待采样" }
            val imeCnt = AnchorA11yService.detectedImePackages.size
            val orgCnt = AnchorA11yService.detectedOrganPackages.size
            tv.text = "2s巡检:${if (wdOn) "在线" else "未开"} · 免疫输入法:${imeCnt} 器官:${orgCnt} · 前台:$frontPkg"
        }
    }

    private fun renderAll() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        navTabViews.forEach { (id, cell, tv) ->
            val selected = id == currentTab
            tv.setTextColor(if (selected) ClaudeTheme.inkPrimary(false) else ClaudeTheme.inkMuted(false))
            cell.background = if (selected) {
                GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(Color.WHITE)
                    setStroke(dp(1), Color.argb(18, 24, 28, 38))
                }
            } else null
        }
        navTabIcons.forEach { (id, iv) ->
            val selected = id == currentTab
            iv.setColorFilter(if (selected) ClaudeTheme.inkPrimary(false) else ClaudeTheme.inkMuted(false))
        }

        heroSlotRef = null
        heroDialRef = null
        liveWaveRef = null
        liveRingRef = null
        liveHwTvRef = null
        liveMinTvRef = null
        shieldWatchdogTvRef = null
        contentCol.removeAllViews()
        when (currentTab) {
            TAB_NOW -> renderNowTab(dp)
            TAB_ARCHIVE -> renderArchiveTab(dp)
            else -> renderShieldTab(dp)
        }
    }

    // ==================== TAB 1: 调度 (Porcelain Atelier 100X · 1焦距主卡 + 15m接力 + 4部委) ====================

    private fun renderNowTab(dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val logicalDay = YumaoDb.todayKey(now)
        val camp = db.activeCampaign()
        val dayPhase = GeminiLiveProbe.resolveCurrentDayPhase(this, now)
        val (hw, liveEval) = GeminiLiveProbe.resolveLiveEvaluationSync(this, AnchorA11yService.latestFrontPackage, now)
        val a11yReady = AnchorA11yService.isEnabledInSettings(this)
        val overlayReady = RefreezeAlarmReceiver.canDrawOverlays(this)
        val notifReady = AnchorLiveNotifListener.isPermissionGranted(this)
        val alarmReady = RefreezeAlarmReceiver.canScheduleExactAlarms(this)
        val pmPower = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batReady = pmPower?.isIgnoringBatteryOptimizations(packageName) == true
        val (shizukuReady, _) = EntertainmentFreezeController.isShizukuReady()
        val readyCnt = listOf(a11yReady, overlayReady, notifReady, alarmReady, batReady, shizukuReady).count { it }

        // 1. Editorial Header: V13 Brand + Health Pill + 3-Gear Energy Switch + Theme Toggle
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(12))
        }
        val leftHead = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(ClaudeTheme.makeDisplayTitle(this, false, "语锚", 22f))
        titleRow.addView(
            ClaudeTheme.makePillBadge(this, false, "V13", ClaudeTheme.sapphire()).apply {
                setPadding(dp(7), dp(2), dp(7), dp(2))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(7) },
        )
        titleRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "护眼") { ClaudeTheme.showEyeThemeSheet(this) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) },
        )
        leftHead.addView(titleRow)

        val subPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(4), dp(9), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.argb(18, 24, 28, 38))
            }
            setOnClickListener { currentTab = TAB_SHIELD; renderAll() }
        }
        listOf(a11yReady, notifReady, overlayReady, alarmReady, batReady, shizukuReady).forEach { ok ->
            subPill.addView(
                View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (ok) ClaudeTheme.signalAccent() else ClaudeTheme.warnAmber())
                    }
                },
                LinearLayout.LayoutParams(dp(5), dp(5)).apply { marginEnd = dp(3) },
            )
        }
        subPill.addView(
            ClaudeTheme.makeMutedText(this, false, "${dayPhase.shortTag} · 保活$readyCnt/6", 10.5f).apply {
                setTextColor(ClaudeTheme.inkBody(false))
                setPadding(dp(3), 0, 0, 0)
            },
        )
        leftHead.addView(subPill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        header.addView(leftHead, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val energyWell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ClaudeTheme.ceramicRecessDrawable(this@MainActivity, 14, "#E6E8EE")
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        listOf(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode.NORMAL_SPRINT to "满血",
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode.LOW_BATTERY to "残血",
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode.ERRAND_WORKDAY to "外出",
        ).forEach { (mode, lbl) ->
            val act = camp.energyMode == mode
            energyWell.addView(
                TextView(this).apply {
                    text = lbl
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(if (act) ClaudeTheme.inkPrimary(false) else ClaudeTheme.inkBody(false))
                    setPadding(dp(9), dp(6), dp(9), dp(6))
                    if (act) background = GradientDrawable().apply { cornerRadius = dp(11).toFloat(); setColor(Color.WHITE) }
                    setOnClickListener {
                        db.updateEnergyMode(mode)
                        Toast.makeText(this@MainActivity, "已切换电量档：${mode.label}", Toast.LENGTH_SHORT).show()
                        renderAll()
                    }
                },
            )
        }
        header.addView(energyWell)
        contentCol.addView(header)

        // 2. Single Focal Glazed Porcelain Hero Card (ChronoArcDial + 12-char Focus + 2 Primary Actions)
        val stateBadgeColor = when (liveEval.state) {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState.LIVE_ONLINE -> ClaudeTheme.signalAccent()
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState.MEDIA_MUTUAL_YIELD,
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState.YIELD_COOLDOWN -> Color.parseColor("#0D7D8C")
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState.TEXT_BRAIN_ACTIVE -> ClaudeTheme.sapphire()
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState.LIVE_PULLBACK_REQUIRED -> ClaudeTheme.vermilion()
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState.NIGHT_OR_BUFFER_STANDBY -> ClaudeTheme.inkMuted(false)
        }
        val heroCard = ClaudeTheme.makePorcelainCard(this, topAccentColor = stateBadgeColor)
        val enforced = YumaoPrefs.companionEnforced(this)
        val chState = YumaoPrefs.activeChallengeState(this)
        val heroTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heroTop.addView(ClaudeTheme.makePillBadge(this, false, liveEval.state.label, stateBadgeColor))
        if (chState != null) {
            val chColor = if (chState.status == ChallengeCodeStatus.TAINTED) ClaudeTheme.vermilion() else ClaudeTheme.sapphire()
            heroTop.addView(
                ClaudeTheme.makePillBadge(this, false, "${chState.code} ${chState.status.label.take(2)}", chColor),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) },
            )
        }
        heroTop.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        heroTop.addView(
            ClaudeTheme.makePillBadge(
                this,
                false,
                if (enforced) "8s抓回:开" else "8s抓回:关",
                if (enforced) ClaudeTheme.signalAccent() else ClaudeTheme.vermilion(),
            ).apply {
                setOnClickListener {
                    val next = !YumaoPrefs.companionEnforced(this@MainActivity)
                    YumaoPrefs.setCompanionEnforced(this@MainActivity, next)
                    Toast.makeText(
                        this@MainActivity,
                        if (next) "已开启 8s 离开 Gemini 强抓回" else "已暂停 8s 强抓回",
                        Toast.LENGTH_SHORT,
                    ).show()
                    renderAll()
                }
            },
        )
        heroCard.addView(heroTop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val pinnedAnchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { camp.tomorrowFirstStep.take(12) }.ifBlank { "点击锁定12字焦点" }
        val passUntil = YumaoPrefs.tempUnfreezeUntilWallMs(this)
        val microEnd = YumaoPrefs.microBlockEndWallMs(this)
        val timerLabel = when {
            passUntil > now -> {
                val s = ((passUntil - now) / 1000L).toInt()
                "%02d:%02d".format(s / 60, s % 60)
            }
            microEnd > now -> {
                val s = ((microEnd - now) / 1000L).toInt()
                "%02d:%02d".format(s / 60, s % 60)
            }
            else -> "%02d:00".format(YumaoPrefs.todayLiveOnlineSec(this) / 60)
        }
        val dialFrac = when {
            microEnd > now -> {
                val tot = (YumaoPrefs.microBlockDurationMin(this).coerceAtLeast(1) * 60_000f)
                ((tot - (microEnd - now).toFloat()) / tot).coerceIn(0.05f, 1f)
            }
            passUntil > now -> 0.85f
            else -> (YumaoPrefs.todayLiveOnlineSec(this) / 3600f).coerceIn(0.08f, 1f)
        }

        val heroSplit = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dial = ChronoArcDialView(this).apply {
            setState(
                timeDisplay = timerLabel,
                fraction = dialFrac,
                codeText = chState?.let { "${it.code}·${it.status.label.take(2)}" } ?: "待开切片",
                status = chState?.status ?: ChallengeCodeStatus.CLEAN,
                caption = when {
                    microEnd > now -> "切片中"
                    passUntil > now -> "放风中"
                    else -> "伴航计"
                },
                animate = true,
            )
        }
        heroDialRef = dial
        heroSplit.addView(dial, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })

        val focusCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        focusCol.addView(
            ClaudeTheme.makeDisplayTitle(this, false, pinnedAnchor, 18.5f).apply {
                setOnClickListener { showPinFocusAnchorDialog() }
            },
        )
        focusCol.addView(
            ClaudeTheme.makeMutedText(this, false, "${dayPhase.subtitle}（点焦点字样修改）", 11f)
                .apply { setPadding(0, dp(2), 0, dp(8)) },
        )
        val minTv = TextView(this).apply {
            text = timerLabel
            visibility = View.GONE
        }
        liveMinTvRef = minTv
        focusCol.addView(minTv)

        val teleStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(7), dp(9), dp(7))
            background = ClaudeTheme.ceramicRecessDrawable(this@MainActivity, 12, "#F2F4F8")
        }
        val wave = LiveWaveformView(this).apply { setLiveActive(AnchorA11yService.latestLiveOnline || liveEval.mediaYieldActiveNow) }
        liveWaveRef = wave
        teleStrip.addView(wave, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(7) })
        val gvStatusText = when (AnchorA11yService.guidedVisionButtonState) {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState.ACTIVE_ON -> "视界开"
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState.READY_OFF -> "视界关"
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState.ABSENT -> "Live"
        }
        val hwTv = ClaudeTheme.makeMutedText(this, false, liveEval.yieldReason.ifBlank { "${liveEval.state.label} · $gvStatusText" }, 10.5f).apply {
            setTextColor(ClaudeTheme.inkBody(false))
        }
        liveHwTvRef = hwTv
        teleStrip.addView(hwTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        focusCol.addView(teleStrip)
        heroSplit.addView(focusCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        heroCard.addView(heroSplit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        heroCard.addView(
            TicketPerforationView(this),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = -dp(16); marginEnd = -dp(16); bottomMargin = dp(6)
            },
        )

        // Two Uncluttered Primary Actions (Zero Overload)
        val primaryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        primaryRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "交图直投 Gemini").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setOnClickListener {
                    if (!ScreenshotHandoffHelper.hasImageReadPermission(this@MainActivity)) {
                        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
                        requestPermissions(arrayOf(perm), 7002)
                    }
                    YumaoPrefs.setCompanionEnforced(this@MainActivity, true)
                    val (_, msg) = GeminiLiveProbe.dispatchToGeminiViaRouter(
                        this@MainActivity,
                        ContextRouterKind.VERIFY_15M,
                        attachLatestScreenshot = true,
                        extraNote = "此刻焦点：$pinnedAnchor",
                    )
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(8) },
        )
        primaryRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "丢碎碎念 (+1m)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setOnClickListener { WindowOverlayGuard.showQuickInboxDumpOverlay(this@MainActivity) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        heroCard.addView(primaryRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val secRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        secRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "随行视界") {
                YumaoPrefs.setCompanionEnforced(this@MainActivity, true)
                YumaoPrefs.setLastCompanionSeenWallMs(this@MainActivity, System.currentTimeMillis())
                val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this@MainActivity)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        secRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "开15m切片") {
                val slices = db.ensureDefaultTodaySlicesIfEmpty()
                val nextSlice = slices.firstOrNull { it.status != "done" }
                startSliceFocus(nextSlice)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        secRow.addView(
            ClaudeTheme.makeGhostChip(this, false, if (liveEval.mediaYieldActiveNow) "让行中" else "互斥30m") {
                YumaoPrefs.setManualYieldUntilWallMs(this@MainActivity, System.currentTimeMillis() + 30 * 60_000L)
                WindowOverlayGuard.showOrUpdateCapsule(this@MainActivity)
                Toast.makeText(this@MainActivity, "已开启 30m 合法互斥休眠", Toast.LENGTH_SHORT).show()
                renderAll()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        heroCard.addView(secRow)
        contentCol.addView(heroCard)

        // 3. 15m Relay Queue + Plan-Incomplete Gate + Bounded Negotiator
        val todaySlices = db.ensureDefaultTodaySlicesIfEmpty()
        val openSlices = todaySlices.filter { it.status != "done" }
        val incomplete = RelayQueueAndNegotiator.isPlanIncomplete(todaySlices)
        val relayCard = ClaudeTheme.makePorcelainCard(
            this,
            tintedMist = true,
            topAccentColor = if (incomplete) ClaudeTheme.warnAmber() else ClaudeTheme.sapphire(),
        )
        val relayTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        relayTop.addView(
            ClaudeTheme.makeSectionTitle(this, false, "15m 接力排班轨道 (${openSlices.size} 块待办)").apply { setPadding(0, 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        relayTop.addView(
            ClaudeTheme.makePillBadge(
                this,
                false,
                if (incomplete) "计划待补全(<2)" else "队列稳健",
                if (incomplete) ClaudeTheme.warnAmber() else ClaudeTheme.signalAccent(),
            ),
        )
        relayCard.addView(relayTop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        relayCard.addView(
            RelayQueueStripView(this).apply {
                setSlices(todaySlices, YumaoPrefs.activeFocusSliceId(this@MainActivity))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) },
        )
        val nextSlice = openSlices.firstOrNull()
        relayCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                false,
                if (nextSlice != null) "下一棒：**${nextSlice.title}** (${nextSlice.durationMin}m · ${WorkProfile.fromCode(nextSlice.workProfileCode).label})"
                else "当前切片已清空！点下方「统筹排班」让 Gemini 接续 2–3 小时。",
                13f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )
        val relayBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        relayBtns.addView(
            ClaudeTheme.makeGhostChip(this, false, "3种合法协商") {
                WindowOverlayGuard.showBoundedNegotiatorOverlay(this@MainActivity) { main.post { renderAll() } }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        relayBtns.addView(
            ClaudeTheme.makeGhostChip(this, false, "贴排班解析") { showWeakApiSliceImportDialog() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        relayBtns.addView(
            ClaudeTheme.makeGhostChip(this, false, "找Gemini排班") {
                GeminiLiveProbe.dispatchToGeminiViaRouter(this@MainActivity, ContextRouterKind.SCHEDULE_DISPATCH)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        relayCard.addView(relayBtns)
        contentCol.addView(relayCard)

        // 4. Unified 4-Channel Earn-Time Token Vault Card
        val tokenBal = YumaoPrefs.breakBankBalanceMin(this)
        val tokenEarned = YumaoPrefs.todayEarnedTokenMin(this, logicalDay)
        val tokenCard = ClaudeTheme.makePorcelainCard(this)
        val tokTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tokTop.addView(
            ClaudeTheme.makeSectionTitle(this, false, "统一赚时间代币库 · $tokenBal / 60m").apply { setPadding(0, 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        tokTop.addView(ClaudeTheme.makePillBadge(this, false, "今日入账 +${tokenEarned}m", ClaudeTheme.signalAccent()))
        tokenCard.addView(tokTop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        tokenCard.addView(
            TokenVaultMeterView(this).apply { setBalance(tokenBal) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) },
        )
        tokenCard.addView(
            ClaudeTheme.makeMutedText(this, false, "干净15m+5m · 3题+3m · 碎片+1m(封顶10m) · 书桌+5m（仅限休息窗单App支取）", 10.5f)
                .apply { setPadding(0, 0, 0, dp(8)) },
        )
        val tokRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tokRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "单App领放风") { showEntertainmentWithdrawDialog() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        tokRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "练3题 +3m") {
                startActivity(Intent(this@MainActivity, QuizGateActivity::class.java).apply {
                    putExtra(QuizGateActivity.EXTRA_REVIEW_ONLY, true)
                    putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 3)
                })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        tokRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "书桌打卡") { showDeskAnchorCheckInDialog() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        tokenCard.addView(tokRow)
        contentCol.addView(tokenCard)

        // 5. 4-Department Architectural 2x2 Grid (Heavy details tucked in focused bottom sheets)
        val hillCamps = YumaoPrefs.campaignHillMetaList(this).filter { it.isActiveWip }
        val openFrags = db.listMemories(kindFilter = "fragment", limit = 20).count { !it.resolved }
        val urgentCount = db.listOpenRealTasks(10).size
        val usageToday = db.summarizeDays(1).firstOrNull()
        val chatStart = YumaoPrefs.continuousGeminiChatStartWallMs(this)
        val contChatMin = if (chatStart > 0L && now > chatStart) ((now - chatStart) / 60_000L).toInt() else 0
        val aiAudit = ChallengeTaintEngine.auditEmptyAiChat(
            aiChatMin = usageToday?.aiMin ?: 0,
            completedWorkMin = (usageToday?.studyMin ?: 0) + (db.countTodayVerificationUnits().first * 10),
            continuousGeminiChatMin = contChatMin,
        )

        fun makeDeptCard(
            num: String,
            iconRes: Int,
            tintColor: Int,
            title: String,
            chip: String,
            bigValue: String,
            desc: String,
            onTap: () -> Unit,
        ): LinearLayout = ClaudeTheme.makePorcelainCard(this, tintedMist = false, topAccentColor = tintColor).apply {
            isClickable = true
            isFocusable = true
            MotionKit.attachSpringPress(this, 0.97f)
            setOnClickListener { onTap() }
            val top = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(ClaudeTheme.makeCeramicIconWell(this@MainActivity, iconRes, tintColor), LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(6) })
            top.addView(
                TextView(this@MainActivity).apply {
                    text = "$num $title"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(ClaudeTheme.inkBody(false))
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            top.addView(ClaudeTheme.makePillBadge(this@MainActivity, false, chip, tintColor))
            addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
            addView(
                TextView(this@MainActivity).apply {
                    text = bigValue
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    typeface = ClaudeTheme.monoBoldTypeface()
                    setTextColor(ClaudeTheme.inkPrimary(false))
                },
            )
            addView(ClaudeTheme.makeMutedText(this@MainActivity, false, desc, 10.5f).apply { setPadding(0, dp(3), 0, 0) })
        }

        val deptRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
        deptRow1.addView(
            makeDeptCard(
                "01",
                R.drawable.ic_v10_fragment,
                ClaudeTheme.signalAccent(),
                "信息收集部",
                "${urgentCount}雷",
                "${openFrags} 条碎片",
                "72h现实排雷 · 1键清淤给Gemini",
            ) { showDepartmentSheet(0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) },
        )
        deptRow1.addView(
            makeDeptCard(
                "02",
                R.drawable.ic_v10_starmap,
                ClaudeTheme.sapphire(),
                "谋划攻坚部",
                "WIP${hillCamps.size}/2",
                hillCamps.firstOrNull()?.let { "${it.hillPos}%" } ?: "待立",
                hillCamps.firstOrNull()?.name?.take(12) ?: "山丘曲线破盲区与10s断点",
            ) { showDepartmentSheet(1) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        contentCol.addView(deptRow1)

        val deptRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
        deptRow2.addView(
            makeDeptCard(
                "03",
                R.drawable.ic_v10_slice,
                Color.parseColor("#0D7D8C"),
                "统筹排班部",
                "${openSlices.size}棒",
                "${openSlices.sumOf { it.durationMin }}m 队列",
                "编辑/拆块 · 自动收割 · 弱API提取",
            ) { showDepartmentSheet(2) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) },
        )
        deptRow2.addView(
            makeDeptCard(
                "04",
                R.drawable.ic_v10_radar,
                if (aiAudit.redLight) ClaudeTheme.vermilion() else ClaudeTheme.warnAmber(),
                "行为审计部",
                if (aiAudit.redLight) "空聊红灯" else "体检",
                "学${usageToday?.studyMin ?: 0}m · 聊${usageToday?.aiMin ?: 0}m",
                "防空聊比值 · 演练台 · 4栏汇报",
            ) { showDepartmentSheet(3) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        contentCol.addView(deptRow2)

        MotionKit.staggerPorcelainEnter(listOf(heroCard, relayCard, tokenCard, deptRow1, deptRow2))
    }

    private fun showPinFocusAnchorDialog() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "钉入 12 字唯一焦点锚点", "全天常驻在悬浮胶囊与通知栏，专治脑子空白忘记要干嘛") { col, d ->
            val et = ClaudeTheme.makeEditText(this, false, "12字以内（例：资料分析第2组前5题）").apply {
                setText(YumaoPrefs.pinnedFocusAnchor12(this@MainActivity))
            }
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "锁定焦点并刷新胶囊").apply {
                    setOnClickListener {
                        val clean = et.text.toString().trim().take(12)
                        if (clean.isNotEmpty()) {
                            YumaoPrefs.setPinnedFocusAnchor12(this@MainActivity, clean)
                            WindowOverlayGuard.showOrUpdateCapsule(this@MainActivity)
                            renderAll()
                        }
                        d.dismiss()
                    }
                },
            )
        }.show()
    }

    private fun showLifecycleAndPopupRehearsalSheet() {
        ClaudeTheme.makeBottomSheetDialog(this, "全天 6 相位与全强化弹窗演练台", "所有弹窗均走独立 UserModal / GuardLock 物理隔离通道") { col, d ->
            val items = listOf(
                "01" to ("P1 · 晨间点火卡" to { WindowOverlayGuard.showMorningIgnitionOverlay(this) }),
                "02" to ("P2 · 零真空下一棒接力" to { WindowOverlayGuard.showNextStepRelayOverlay(this, "刚完成 20m 专注切片", 4) }),
                "03" to ("P3 · 离屏 40m 归因抓回" to { WindowOverlayGuard.showIdleRetroCaptureOverlay(this, 40) }),
                "04" to ("P4 · 13:45 午后半日重校准" to { WindowOverlayGuard.showMiddayRecalibrateOverlay(this) }),
                "05" to ("P5 · 21:30 晚间封账与明日交接" to { WindowOverlayGuard.showEveningWrapUpOverlay(this) }),
                "06" to ("4 类高密度结构化微报 (+3~5m)" to { WindowOverlayGuard.showMicroReportHubOverlay(this) }),
                "07" to ("二类刚需限时闸（闲鱼演练）" to { WindowOverlayGuard.showUtilityTimedPassOverlay(this, "com.taobao.idlefish", "闲鱼(演练)") }),
                "08" to ("新应用智能分诊台" to { WindowOverlayGuard.showUnclassifiedTriageOverlay(this, "com.example.demo", "未知新应用(演练)") }),
                "09" to ("三类硬锁 + 紧急放松条例" to { WindowOverlayGuard.showHardInterceptOverlay(this, "com.ss.android.ugc.aweme", "抖音(演练)", "红区强锁演练", 0) }),
                "10" to ("唤醒 / 刷新边缘随行胶囊" to { YumaoPrefs.setFloatingCapsuleEnabled(this, true); WindowOverlayGuard.showOrUpdateCapsule(this) }),
            )
            items.forEachIndexed { idx, (num, pair) ->
                if (idx > 0) col.addView(ClaudeTheme.makeHairlineDivider(this, false))
                col.addView(
                    ClaudeTheme.makeIndexedRowItem(this, false, num, pair.first, "点击立即弹出实景卡片") {
                        d.dismiss()
                        pair.second()
                    },
                )
            }
        }.show()
    }

    private fun swapHeroTicketSmooth(dir: Int, dp: (Int) -> Int) {
        val slot = heroSlotRef ?: return
        MotionKit.animateTicketSwap(slot, dir) {
            heroTicketIdx = if (dir >= 0) (heroTicketIdx + 1) % 3 else (heroTicketIdx + 2) % 3
            renderHeroDeckInto(slot, dp)
        }
    }

    private fun renderHeroDeckInto(heroSlot: FrameLayout, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val enforced = YumaoPrefs.companionEnforced(this)
        val compMode = YumaoPrefs.companionMode(this)
        val hwSignals = AnchorLiveSignalSensor.collectSync(this)
        val liveActive = hwSignals.effectiveMicOrVoice || hwSignals.effectiveScreenShare || hwSignals.effectiveCamera || AnchorA11yService.latestGuidedVisionOverlay

        liveWaveRef = null
        liveRingRef = null
        liveHwTvRef = null
        liveMinTvRef = null
        heroSlot.removeAllViews()

        val deckContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        val leftFanCard = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#FBF2EE"), Color.parseColor("#F5E6DF")),
            ).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1).coerceAtLeast(1), Color.argb(20, 24, 28, 38))
            }
            rotation = -2.4f
        }
        val rightFanCard = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#EFF4FC"), Color.parseColor("#E3ECF9")),
            ).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1).coerceAtLeast(1), Color.argb(20, 24, 28, 38))
            }
            rotation = 2.4f
        }
        deckContainer.addView(
            leftFanCard,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(64),
            ).apply { topMargin = dp(2); marginStart = dp(14); marginEnd = dp(14) },
        )
        deckContainer.addView(
            rightFanCard,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(64),
            ).apply { topMargin = dp(2); marginStart = dp(14); marginEnd = dp(14) },
        )

        val deckCard = ClaudeTheme.makePorcelainCard(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(10) }
        }
        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heroEyebrow = when (heroTicketIdx) {
            0 -> if (enforced) "伴航维持中 · ${compMode.label}" else "Gemini 三态随行伴航 · ${compMode.label}"
            1 -> "今日切片积木计划（左滑或点按切卡）"
            else -> "10m 极简硬验收（1 段话 + 随机抽查）"
        }
        headRow.addView(
            TextView(this).apply {
                text = heroEyebrow
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(if (enforced) ClaudeTheme.signalAccent() else ClaudeTheme.sapphire())
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        navRow.addView(ClaudeTheme.makeGhostChip(this, false, "<") { swapHeroTicketSmooth(-1, dp) })
        navRow.addView(
            ClaudeTheme.makeMutedText(this, false, " ${heroTicketIdx + 1}/3 ", 11.5f).apply {
                typeface = ClaudeTheme.monoBoldTypeface()
            },
        )
        navRow.addView(ClaudeTheme.makeGhostChip(this, false, ">") { swapHeroTicketSmooth(1, dp) })
        headRow.addView(navRow)
        deckCard.addView(headRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val caliper = CaliperRulerView(this).apply { setTicketIndex(heroTicketIdx) }

        when (heroTicketIdx) {
            0 -> {
                val topRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                titleCol.addView(ClaudeTheme.makeDisplayTitle(this, false, compMode.label, 18.5f))
                titleCol.addView(ClaudeTheme.makeMutedText(this, false, compMode.shortHint, 12f).apply { setPadding(0, dp(2), 0, 0) })
                topRow.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val ring = KeepaliveRingView(this).apply {
                    val lastHb = YumaoPrefs.lastHeartbeatSpokenWallMs(this@MainActivity)
                    val secSince = if (lastHb > 0L) ((now - lastHb) / 1000L).toInt() else 18
                    setProgress((90 - secSince.mod(90)).coerceIn(0, 90), liveActive)
                }
                liveRingRef = ring
                topRow.addView(ring)
                deckCard.addView(topRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

                val modePillRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                CompanionMode.entries.forEachIndexed { i, m ->
                    val sel = m == compMode
                    val labelShort = when (m) {
                        CompanionMode.TEXT_HOME -> "文字主页"
                        CompanionMode.SCREEN_SHARE -> "屏幕共享"
                        CompanionMode.GUIDED_VISION -> "随行视界"
                    }
                    modePillRow.addView(
                        TextView(this).apply {
                            text = labelShort
                            gravity = Gravity.CENTER
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            typeface = ClaudeTheme.thickTitleTypeface()
                            setTextColor(if (sel) Color.WHITE else ClaudeTheme.inkBody(false))
                            setPadding(dp(8), dp(7), dp(8), dp(7))
                            background = ClaudeTheme.buttonBackground(
                                this@MainActivity,
                                if (sel) ClaudeTheme.sapphire() else ClaudeTheme.softPillColor(false),
                                ClaudeTheme.rippleTintColor(false),
                                radiusDp = 12,
                            )
                            setOnClickListener {
                                YumaoPrefs.setCompanionMode(this@MainActivity, m)
                                WindowOverlayGuard.showOrUpdateCapsule(this@MainActivity)
                                renderHeroDeckInto(heroSlot, dp)
                            }
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (i < 2) marginEnd = dp(6) },
                    )
                }
                deckCard.addView(modePillRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

                val teleStrip = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(11), dp(8), dp(11), dp(8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(Color.parseColor("#F4F5F8"))
                    }
                }
                val wave = LiveWaveformView(this).apply { setLiveActive(liveActive) }
                liveWaveRef = wave
                teleStrip.addView(wave, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10) })
                val kernelVal = when {
                    hwSignals.shizukuKernelUsed && hwSignals.kernelSourceSummary.isNotBlank() -> hwSignals.kernelSourceSummary
                    hwSignals.shizukuKernelUsed -> "在线"
                    else -> "待"
                }
                val hwLine = listOf(
                    "麦" to if (hwSignals.effectiveMicOrVoice) "在线" else "待",
                    "屏" to if (hwSignals.effectiveScreenShare) "在线" else "待",
                    "镜" to if (hwSignals.effectiveCamera) "在线" else "待",
                    "通" to if (hwSignals.notifLiveActive || hwSignals.notifScreenShareActive) "在线" else "待",
                    "核" to kernelVal,
                ).joinToString(" ") { (k, v) -> "$k:$v" }
                val hwTv = ClaudeTheme.makeMutedText(this, false, "信号  $hwLine", 11f).apply {
                    setTextColor(ClaudeTheme.inkBody(false))
                }
                liveHwTvRef = hwTv
                teleStrip.addView(hwTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                deckCard.addView(teleStrip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

                val liveSec = YumaoPrefs.todayLiveOnlineSec(this)
                val ctaRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val statsLeft = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val minTv = TextView(this).apply {
                    text = "${liveSec / 60}m"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
                    typeface = ClaudeTheme.monoBoldTypeface()
                    setTextColor(ClaudeTheme.inkPrimary(false))
                }
                liveMinTvRef = minTv
                statsLeft.addView(minTv)
                statsLeft.addView(ClaudeTheme.makeMutedText(this, false, if (enforced) "脱离8s抓回已武装" else "今日伴航累计", 11f))
                ctaRow.addView(statsLeft, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                ctaRow.addView(
                    ClaudeTheme.makeStoneButton(this, false, if (YumaoPrefs.floatingCapsuleEnabled(this)) "刷新随行球" else "开启随行球").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(dp(10), dp(10), dp(10), dp(10))
                        setOnClickListener {
                            YumaoPrefs.setFloatingCapsuleEnabled(this@MainActivity, true)
                            WindowOverlayGuard.showOrUpdateCapsule(this@MainActivity)
                            Toast.makeText(this@MainActivity, "磁吸随行胶囊已贴边就绪", Toast.LENGTH_SHORT).show()
                            renderHeroDeckInto(heroSlot, dp)
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) },
                )
                ctaRow.addView(
                    ClaudeTheme.makeTerracottaButton(this, "伴航并直连").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        setOnClickListener {
                            val nowClick = System.currentTimeMillis()
                            YumaoPrefs.setCompanionEnforced(this@MainActivity, true)
                            YumaoPrefs.setLastCompanionSeenWallMs(this@MainActivity, nowClick)
                            val nonce = HardVerificationEngine.generateBriefNonce(nowClick)
                            YumaoPrefs.setLastBriefNonce(this@MainActivity, nonce)
                            YumaoPrefs.armConnectingProtectWindow(this@MainActivity, 25)
                            val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@MainActivity, copyBriefFirst = true)
                            Toast.makeText(this@MainActivity, "$msg（已开8s伴航 · #$nonce）", Toast.LENGTH_LONG).show()
                            renderAll()
                        }
                    },
                )
                deckCard.addView(ctaRow)
            }
            1 -> {
                val slices = db.ensureDefaultTodaySlicesIfEmpty()
                val curProf = YumaoPrefs.activeWorkProfile(this)
                val starTitleMap = db.listStarNodes().associate { it.id to it.title }
                deckCard.addView(ClaudeTheme.makeMutedText(this, false, "当前工作台：${curProf.label}（点击切片编辑/一刀切，点开干即锁当前台）", 11.5f).apply { setPadding(0, 0, 0, dp(8)) })
                val visibleSlices = if (showAllSlicesExpanded) slices else slices.take(4)
                visibleSlices.forEachIndexed { idx, s ->
                    val done = s.status == "done"
                    if (idx > 0) deckCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(2), dp(8), dp(2), dp(8))
                        setOnClickListener { showSliceEditorDialog(s) }
                    }
                    val dot = View(this).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(if (done) ClaudeTheme.signalAccent() else ClaudeTheme.sapphire())
                        }
                    }
                    row.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) })
                    val txtCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    txtCol.addView(
                        TextView(this).apply {
                            text = if (done) "[已完成] ${s.title}" else s.title
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                            typeface = ClaudeTheme.thickTitleTypeface()
                            setTextColor(if (done) ClaudeTheme.inkMuted(false) else ClaudeTheme.inkPrimary(false))
                        },
                    )
                    val linkedLabel = starTitleMap[s.linkedStarNodeId]?.let { " · 星标:${it.take(8)}" }.orEmpty()
                    txtCol.addView(ClaudeTheme.makeMutedText(this, false, "${s.durationMin}m · ${WorkProfile.fromCode(s.workProfileCode).label}$linkedLabel", 11f))
                    row.addView(txtCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    if (!done) {
                        row.addView(ClaudeTheme.makeGhostChip(this, false, "开干") { startSliceFocus(s) })
                    }
                    deckCard.addView(row)
                }
                if (slices.size > 4) {
                    deckCard.addView(
                        ClaudeTheme.makeGhostChip(
                            this,
                            false,
                            if (showAllSlicesExpanded) "收起部分切片 (${slices.size})" else "展开全部 ${slices.size} 块切片",
                        ) {
                            showAllSlicesExpanded = !showAllSlicesExpanded
                            renderHeroDeckInto(heroSlot, dp)
                        },
                        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) },
                    )
                }
                val sliceBtnRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(8), 0, 0)
                }
                sliceBtnRow.addView(
                    ClaudeTheme.makeTerracottaButton(this, "+ 新建 / 拆 10m 切片").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener { showSliceEditorDialog(null) }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
                )
                sliceBtnRow.addView(
                    ClaudeTheme.makeStoneButton(this, false, "切换工作台").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener { showWorkProfilePicker() }
                    },
                )
                deckCard.addView(sliceBtnRow)
            }
            else -> {
                val openQs = db.listOpenProactiveQuestions(3).map { it.questionText }
                val q = HardVerificationEngine.pickPromptQuestion((now / 1000L).toInt(), openQs)
                deckCard.addView(ClaudeTheme.makeDisplayTitle(this, false, "上方引导题 · 1 段话直过", 17.5f).apply { setPadding(0, 0, 0, dp(6)) })
                deckCard.addView(
                    ClaudeTheme.makeBodyText(this, false, q, 13.5f).apply {
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        background = ClaudeTheme.mistTintedDrawable(this@MainActivity, 12)
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) },
                )
                deckCard.addView(
                    ClaudeTheme.makeTerracottaButton(this, "打开 1 段硬验收台 (+4m 存款 & 点亮星图)").apply {
                        setOnClickListener { startActivity(Intent(this@MainActivity, VerificationSubmitActivity::class.java)) }
                    },
                )
            }
        }
        deckCard.addView(
            TicketPerforationView(this),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
                bottomMargin = dp(2)
                marginStart = -dp(16)
                marginEnd = -dp(16)
            },
        )
        deckCard.addView(caliper, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) })
        deckContainer.addView(deckCard)
        heroSlot.addView(deckContainer)
    }

    // ==================== TAB 2: 档案 (图谱 · 瓷砖日历 · 万世铭星图) ====================

    private fun renderArchiveTab(dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val today = YumaoDb.todayKey()
        val prefix = when (archiveGranularity) {
            GRAN_MONTH -> today.take(7)
            GRAN_YEAR -> today.take(4)
            else -> selectedCalDayKey.ifBlank { today }
        }

        // Header + Day / Month / Year Segmented Control
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(12))
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(ClaudeTheme.makeDisplayTitle(this, false, "执行档案与图谱", 19.5f))
        left.addView(ClaudeTheme.makeMutedText(this, false, "24h 分布 · 长期收集器 · 万世铭星图", 11.5f))
        top.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val granWell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#E3E4EA"))
            }
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        listOf(GRAN_DAY to "日", GRAN_MONTH to "月", GRAN_YEAR to "年").forEach { (g, lbl) ->
            val sel = archiveGranularity == g
            granWell.addView(
                TextView(this).apply {
                    text = lbl
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(if (sel) ClaudeTheme.inkPrimary(false) else ClaudeTheme.inkBody(false))
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    if (sel) {
                        background = GradientDrawable().apply {
                            cornerRadius = dp(11).toFloat()
                            setColor(Color.WHITE)
                        }
                    }
                    setOnClickListener {
                        archiveGranularity = g
                        renderAll()
                    }
                },
            )
        }
        top.addView(granWell)
        contentCol.addView(top)

        // 0. Interactive Shape Up Hill Chart Card (WIP<=2) + Anti-Empty-AI-Chat Red Light
        val now = System.currentTimeMillis()
        val hillCard = ClaudeTheme.makePorcelainCard(this, topAccentColor = ClaudeTheme.sapphire())
        val hillHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        hillHead.addView(
            ClaudeTheme.makeSectionTitle(this, false, "长线山丘作战图 (WIP≤2 · 破盲区)").apply { setPadding(0, 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        hillHead.addView(ClaudeTheme.makeGhostChip(this, false, "谋划攻坚单") {
            GeminiLiveProbe.dispatchToGeminiViaRouter(this@MainActivity, ContextRouterKind.CAMPAIGN_HILL)
        })
        hillCard.addView(hillHead, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val hillList = YumaoPrefs.campaignHillMetaList(this)
        val hillChart = ShapeUpHillChartView(this).apply {
            setCampaigns(hillList)
            onCampaignTap = { tapped -> showHillCampaignEditorSheet(tapped) }
        }
        hillCard.addView(hillChart, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        hillList.filter { it.isActiveWip }.forEach { hc ->
            hillCard.addView(
                ClaudeTheme.makeMutedText(this, false, "• ${hc.name} [${hc.zoneLabel()}] 10s断点：${hc.lastBreakpoint10s}", 11f)
                    .apply {
                        setPadding(0, dp(2), 0, dp(2))
                        setOnClickListener { showHillCampaignEditorSheet(hc) }
                    },
            )
        }
        contentCol.addView(hillCard)

        // 1. Mist-Tinted 24h Timeline Ribbon + Multi-Bar Distribution (True Period Aggregation)
        val chartCard = ClaudeTheme.makePorcelainCard(this, tintedMist = true)
        val summary = db.summarizeLedgerPeriod(prefix)
        val liveMin = YumaoPrefs.todayLiveOnlineSec(this) / 60
        val periodStats = RewardWheelAndSlices.aggregatePeriodStats(
            prefix = prefix,
            days = db.summarizeDays(365),
            todayKey = today,
            todayLiveMin = liveMin,
        )
        chartCard.addView(
            ClaudeTheme.makeSectionTitle(
                this,
                false,
                "${prefix} · 硬验收 ${summary.totalVerifyUnits} 格 (${summary.totalFocusMin}m) · 碎片 ${summary.totalFragments} 条",
            ),
        )
        val archUsage = db.summarizeDays(1).firstOrNull()
        val archChatStart = YumaoPrefs.continuousGeminiChatStartWallMs(this)
        val archContMin = if (archChatStart > 0L && now > archChatStart) ((now - archChatStart) / 60_000L).toInt() else 0
        val archAudit = ChallengeTaintEngine.auditEmptyAiChat(
            aiChatMin = archUsage?.aiMin ?: 0,
            completedWorkMin = (archUsage?.studyMin ?: 0) + (db.countTodayVerificationUnits().first * 10),
            continuousGeminiChatMin = archContMin,
        )
        chartCard.addView(
            ClaudeTheme.makePillBadge(
                this,
                false,
                if (archAudit.redLight) "🔴 ${archAudit.nudgeMessage}" else "🟢 防空聊正常 · ${archAudit.ratioText}",
                if (archAudit.redLight) ClaudeTheme.vermilion() else ClaudeTheme.signalAccent(),
            ),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        val ribbon = TimelineRibbonView(this).apply {
            setHourlyProfile(
                hourlyStudyMin = periodStats.hourlyStudyMin,
                hourlyGreyMin = periodStats.hourlyGreyMin,
                entTotalMin = periodStats.entMin,
                liveMin = periodStats.liveMin,
            )
        }
        chartCard.addView(ribbon, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        chartCard.addView(ClaudeTheme.makeMutedText(this, false, "色带图例：绿=专注切片  蓝=伴航  琥珀=刚需  朱红=娱乐", 11f).apply { setPadding(0, 0, 0, dp(10)) })

        // Stepped category distribution bars
        val barsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(dp(4), dp(8), dp(4), dp(2))
        }
        val studyM = periodStats.studyMin
        val entM = periodStats.entMin
        val maxVal = maxOf(studyM, periodStats.liveMin, summary.totalFragments * 10, summary.totalVerifyUnits * 10, entM, 30)
        listOf(
            Triple("学习", studyM, ClaudeTheme.signalAccent()),
            Triple("伴航", periodStats.liveMin, ClaudeTheme.sapphire()),
            Triple("验收", summary.totalVerifyUnits * 10, Color.parseColor(PorcelainTokens.GOLD_ENGRAVED)),
            Triple("碎片", summary.totalFragments * 10, ClaudeTheme.warnAmber()),
            Triple("娱乐", entM, ClaudeTheme.vermilion()),
        ).forEachIndexed { idx, (lbl, v, colInt) ->
            val colBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            val barH = ((v.toFloat() / maxVal) * dp(54)).toInt().coerceIn(dp(8), dp(58))
            val bar = View(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(colInt)
                }
            }
            colBox.addView(ClaudeTheme.makeMutedText(this, false, "${v}", 10.5f))
            colBox.addView(bar, LinearLayout.LayoutParams(dp(22), barH).apply { topMargin = dp(3); bottomMargin = dp(4) })
            colBox.addView(ClaudeTheme.makeMutedText(this, false, lbl, 11f))
            MotionKit.animateBarGrow(bar, delayMs = idx * 35L)
            barsRow.addView(colBox, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        chartCard.addView(barsRow)
        contentCol.addView(chartCard)

        // 2. Dispatch Audit Stream (latest Gemini / auto-lock / relay decisions)
        val auditLogs = db.listDispatchLogs(limit = 16, days = 3)
        val auditCard = ClaudeTheme.makePorcelainCard(this)
        val auditHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        auditHead.addView(
            TextView(this).apply {
                text = "Gemini 与调度执行审计流 (${auditLogs.size})"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(ClaudeTheme.inkPrimary(false))
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        auditHead.addView(ClaudeTheme.makeGhostChip(this, false, "星图/日历") { showFullscreenStarMapDialog() })
        auditCard.addView(auditHead, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        if (auditLogs.isEmpty()) {
            auditCard.addView(ClaudeTheme.makeMutedText(this, false, "暂无近期调度记录。", 12f))
        } else {
            val dFmt = SimpleDateFormat("MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
            auditLogs.take(8).forEachIndexed { idx, row ->
                if (idx > 0) auditCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
                val rBox = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(2), dp(7), dp(2), dp(7))
                }
                rBox.addView(ClaudeTheme.makeMutedText(this, false, "${dFmt.format(Date(row.createdAt))} · ${row.channel} · ${row.outcome.label}", 10.5f))
                rBox.addView(ClaudeTheme.makeBodyText(this, false, "**${row.target}**  ${row.verdictText.take(44)}", 12.5f))
                auditCard.addView(rBox)
            }
        }
        contentCol.addView(auditCard)

        // 4. Obsidian Export & 4 Durable Vault Files Preview
        val obsCard = ClaudeTheme.makePorcelainCard(this)
        val obsHeadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }
        obsHeadRow.addView(
            TextView(this).apply {
                text = "Obsidian 4+1 主权金库同步"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(ClaudeTheme.inkPrimary(false))
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        obsHeadRow.addView(ClaudeTheme.makeGhostChip(this, false, "预览 .md") { showMarkdownPreviewDialog(prefix) })
        obsCard.addView(obsHeadRow)
        obsCard.addView(ClaudeTheme.makeMutedText(this, false, "状态：${YumaoPrefs.lastObsidianAutoWriteStatus(this)}", 11.5f).apply { setPadding(0, 0, 0, dp(8)) })
        val vaultFiles = LifeLedgerExporter.buildFourVaultFilesSync(this)
        val vaultTabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(8)) }
        vaultFiles.forEach { (fname, body) ->
            vaultTabs.addView(
                ClaudeTheme.makeGhostChip(this, false, fname.substringBefore('.').take(8)) {
                    showRawMarkdownSheet(fname, body)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
            )
        }
        obsCard.addView(vaultTabs)
        val obsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        obsRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "绑定手机目录").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    }
                    runCatching { startActivityForResult(intent, REQ_PICK_OBSIDIAN_TREE) }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        obsRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "双通道同步").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    LifeLedgerExporter.autoExportTodayAsync(this@MainActivity, forceSyncPc = true) { msg ->
                        main.post { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show(); renderAll() }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        obsRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "打包喂 Gemini").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    val unproc = db.listUnprocessedLedgerEntries(25)
                    val prompt = LifeLedgerModels.buildGeminiDigestPrompt(prefix, unproc, summary)
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚碎片加工包", prompt))
                    db.markLedgerEntriesProcessed(unproc.map { it.id })
                    GeminiLiveProbe.launchGeminiApp(this@MainActivity, copyBriefFirst = false)
                    Toast.makeText(this@MainActivity, "已复制 ${unproc.size} 条碎片与出题指令", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f),
        )
        obsCard.addView(obsRow)
        contentCol.addView(obsCard)

        // Entries List (Tear-Ticket Stub Rows)
        val entries = db.listLifeLedgerByPrefix(prefix, limit = 60)
        val logCard = ClaudeTheme.makePorcelainCard(this)
        logCard.addView(ClaudeTheme.makeSectionTitle(this, false, "撕票记录流水 (${entries.size} 条)"))
        if (entries.isEmpty()) {
            logCard.addView(ClaudeTheme.makeMutedText(this, false, "该日期暂无记录。", 12.5f))
        } else {
            val tFmt = SimpleDateFormat("MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
            entries.forEach { e ->
                val accentColor = when (e.entryType) {
                    LedgerEntryType.VERIFY_10M -> ClaudeTheme.signalAccent()
                    LedgerEntryType.QUESTION_ANSWER -> ClaudeTheme.sapphire()
                    LedgerEntryType.FRAGMENT -> ClaudeTheme.warnAmber()
                    else -> ClaudeTheme.inkBody(false)
                }
                val stubVal = when (e.entryType) {
                    LedgerEntryType.VERIFY_10M -> "+10m"
                    LedgerEntryType.QUESTION_ANSWER -> "追问"
                    LedgerEntryType.FRAGMENT -> "碎片"
                    else -> e.entryType.label.take(3)
                }
                val stubCard = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(Color.parseColor("#F9FAFC"))
                        setStroke(dp(1).coerceAtLeast(1), Color.argb(20, 24, 28, 38))
                    }
                }
                val leftCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(10), dp(10))
                }
                val metaRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                metaRow.addView(
                    View(this).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(accentColor)
                        }
                    },
                    LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(6) },
                )
                metaRow.addView(ClaudeTheme.makeMutedText(this, false, "${tFmt.format(Date(e.createdAt))} · ${e.category.tag} · ${e.entryType.label}", 10.5f))
                leftCol.addView(metaRow)
                leftCol.addView(ClaudeTheme.makeBodyText(this, false, "**${e.title}**", 13.5f).apply { setPadding(0, dp(2), 0, 0) })
                if (e.doneSlot.isNotBlank()) leftCol.addView(ClaudeTheme.makeMutedText(this, false, e.doneSlot, 11.5f).apply { setPadding(0, dp(2), 0, 0) })

                val vDiv = View(this).apply { setBackgroundColor(Color.argb(30, 24, 28, 38)) }
                val rightStub = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                }
                rightStub.addView(
                    TextView(this).apply {
                        text = stubVal
                        gravity = Gravity.CENTER
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = ClaudeTheme.monoBoldTypeface()
                        setTextColor(accentColor)
                    },
                )
                stubCard.addView(leftCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                stubCard.addView(vDiv, LinearLayout.LayoutParams(dp(1).coerceAtLeast(1), LinearLayout.LayoutParams.MATCH_PARENT).apply { topMargin = dp(8); bottomMargin = dp(8) })
                stubCard.addView(rightStub, LinearLayout.LayoutParams(dp(66), LinearLayout.LayoutParams.WRAP_CONTENT))
                logCard.addView(stubCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }
        contentCol.addView(logCard)
    }

    // ==================== TAB 2: 防线 (OriginOS 保活 · 第0层动态免疫 · 条例与题库) ====================

    private fun renderShieldTab(dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val a11yReady = AnchorA11yService.isEnabledInSettings(this)
        val overlayReady = RefreezeAlarmReceiver.canDrawOverlays(this)
        val (shizukuReady, shizukuCode) = EntertainmentFreezeController.isShizukuReady()
        val usageReady = UsageStatsCollector.hasUsageStatsAccess(this)
        val notifReady = AnchorLiveNotifListener.isPermissionGranted(this)
        val alarmReady = RefreezeAlarmReceiver.canScheduleExactAlarms(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batIgnored = pm?.isIgnoringBatteryOptimizations(packageName) == true

        // 1. Layer 0 Dynamic Immunity Board (OS IMEs + System Organs: Gallery/Files/Camera/Dialer)
        val constCard = ClaudeTheme.makePorcelainCard(this, topAccentColor = ClaudeTheme.signalAccent())
        constCard.addView(
            ClaudeTheme.makePillBadge(this, false, "第 0 层宪法 · 全器官 + 输入法 OS 动态免疫", ClaudeTheme.signalAccent()),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        val imes = AnchorA11yService.detectedImeDetails
        val imeLine = if (imes.isEmpty()) {
            "无障碍激活后自动枚举 InputMethodManager"
        } else {
            imes.joinToString("、") { (p, l) -> "$l ($p)" }
        }
        val organs = AnchorA11yService.detectedOrganDetails
        val organLine = if (organs.isEmpty()) {
            "图库/选图器/相机/拨号/短信将在服务上线后自动枚举"
        } else {
            organs.take(10).joinToString("、") { (p, l) -> "$l(${p.substringAfterLast('.')})" }
        }
        constCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                false,
                "**已动态免疫输入法 (${imes.size})**：$imeLine\n**已动态免疫基础器官 (${organs.size})**：$organLine\n**底层窗口过滤**：严格忽略 TYPE_INPUT_METHOD / TYPE_SYSTEM / SystemUI。",
                12f,
            ),
        )
        contentCol.addView(constCard)

        // 1.5 Physical Desk Anchor & 3-Stage Proactive Escalator Card
        val deskCard = ClaudeTheme.makePorcelainCard(this)
        deskCard.addView(ClaudeTheme.makeSectionTitle(this, false, "实体书桌锚点 & 3 阶强主动引擎"))
        val deskToken = YumaoPrefs.deskAnchorCodeToken(this)
        val boundUid = YumaoPrefs.deskAnchorNfcUid(this)
        val deskRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        deskRow.addView(
            DeskQrCardView(this).apply { setToken(deskToken) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) },
        )
        val deskInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        deskInfo.addView(ClaudeTheme.makeBodyText(this, false, "**书桌码：$deskToken**\nNFC 标签：${if (boundUid.isBlank()) "未绑定（点下方绑定后贴靠手机）" else "已绑定 $boundUid"}", 12.5f))
        deskInfo.addView(ClaudeTheme.makeMutedText(this, false, "截图打印贴书桌，破冰或早起门禁一碰直接解锁 +5m", 11f).apply { setPadding(0, dp(4), 0, 0) })
        deskRow.addView(deskInfo, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        deskCard.addView(deskRow)
        val deskBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        deskBtnRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "贴近NFC绑定") {
                nfcBindPending = true
                Toast.makeText(this@MainActivity, "请将 NFC 标签贴近手机背面感应区完成绑定", Toast.LENGTH_LONG).show()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        deskBtnRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "演练5m回马枪") {
                WindowOverlayGuard.showStillWorkingCheckOverlay(this@MainActivity, YumaoPrefs.pinnedFocusAnchor12(this@MainActivity).ifBlank { "演练既定首步" })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        deskBtnRow.addView(
            ClaudeTheme.makeGhostChip(this, false, "演练3阶接管") {
                startActivity(Intent(this@MainActivity, ProactivePopupActivity::class.java).apply {
                    putExtra(ProactivePopupActivity.EXTRA_PREVIEW_MODE, true)
                    putExtra(ProactivePopupActivity.EXTRA_ESCALATION_STAGE, 2)
                    putExtra(ProactivePopupActivity.EXTRA_TRIGGER_REASON, "3阶主动升级视觉演练")
                })
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        deskCard.addView(deskBtnRow)
        contentCol.addView(deskCard)

        // 2. OriginOS 24h Keep-Alive Survival Meter
        val diagCard = ClaudeTheme.makePorcelainCard(this, tintedMist = true)
        diagCard.addView(ClaudeTheme.makeSectionTitle(this, false, "OriginOS 24h 全天保活体检仪"))
        val frontPkgNow = AnchorA11yService.latestFrontPackage.orEmpty().ifBlank { "等待采样" }
        val diagTv = ClaudeTheme.makeMutedText(
            this,
            false,
            "2s巡检:${if (AnchorA11yService.watchdogAlive) "在线" else "未开"} · 动态免疫输入法:${AnchorA11yService.detectedImePackages.size}款 · 前台:$frontPkgNow",
            11.5f,
        ).apply {
            setTextColor(ClaudeTheme.inkBody(false))
            setPadding(0, 0, 0, dp(10))
        }
        shieldWatchdogTvRef = diagTv
        diagCard.addView(diagTv)
        listOf(
            Triple("无障碍守卫 & 随行视界识别", if (a11yReady) "运行中（含 2s 自愈）" else "未开（点此直达无障碍）", a11yReady) to {
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }; Unit
            },
            Triple("通知读取（解锁 MediaSession 音频互斥）", if (notifReady) "已开启（网课视频自动让行）" else "未开（影响自动识别正在播课）", notifReady) to {
                runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }; Unit
            },
            Triple("顶层悬浮窗（物理双通道瓷感卡）", if (overlayReady) "已授权" else "未授权（点此开启）", overlayReady) to {
                RefreezeAlarmReceiver.openOverlaySettings(this)
            },
            Triple("精确闹钟（04:00 日切与全天相位）", if (alarmReady) "已授权（Doze 不休眠）" else "未授权（点此开精确闹钟）", alarmReady) to {
                RefreezeAlarmReceiver.openExactAlarmSettings(this)
            },
            Triple("电池无限制 + 用时统计", "用时:${if (usageReady) "开" else "关"}  白名单:${if (batIgnored) "开" else "关"}", usageReady && batIgnored) to {
                if (!usageReady) runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                else runCatching { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
                Unit
            },
            Triple("Shizuku 静态冻结 + appops", if (shizukuReady) "在线（强压制可用）" else "离线 ($shizukuCode · 可点此启)", shizukuReady) to {
                EntertainmentFreezeController.openShizukuApp(this); Unit
            },
        ).forEachIndexed { idx, (triple, action) ->
            if (idx > 0) diagCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
            diagCard.addView(
                ClaudeTheme.makeIndexedRowItem(this, false, if (triple.third) "OK" else "!", triple.first, triple.second) { action() },
            )
        }
        diagCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                false,
                "vivo OriginOS 防杀建议：请去系统「i管家/应用管理」开启语锚自启动与高耗电允许，并在多任务界面下拉锁定语锚卡片。",
                11f,
            ).apply { setPadding(0, dp(8), 0, dp(10)) },
        )
        diagCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "校准防线并解冻一/二类应用（仅锁红区）").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    EntertainmentFreezeController.unsuspendTier2AndStudyIfNeeded(this@MainActivity) { _, m ->
                        EntertainmentFreezeController.freezeBlacklist(this@MainActivity, "calibrate")
                        main.post { Toast.makeText(this@MainActivity, m, Toast.LENGTH_LONG).show(); renderAll() }
                    }
                }
            },
        )
        contentCol.addView(diagCard)

        // 3. Emergency Relaxation Policy & Local Quiz Bank Manager
        val emgCard = ClaudeTheme.makePorcelainCard(this)
        val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(System.currentTimeMillis())
        val uUsed = YumaoPrefs.emergencyUrgent10mUsedToday(this, logicalDay)
        val oUsed = YumaoPrefs.emergencyOuting30mUsedToday(this, logicalDay)
        val pendingRec = YumaoPrefs.emergencyPendingReceiptLabel(this)
        val qCount = db.quizBankCount()

        emgCard.addView(ClaudeTheme.makeSectionTitle(this, false, "紧急放松条例 & 本地自证题库 ($qCount 题)"))
        emgCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                false,
                "• **紧急配额 ($logicalDay)**：10m 紧急 `余${2 - uUsed}/2` ｜ 30m 外出 `余${1 - oUsed}/1`\n• **到点回执状态**：${if (pendingRec.isBlank()) "已清零无欠账" else "待交回执「$pendingRec」（交清前锁定新申请）"}",
                12.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )
        if (pendingRec.isNotBlank()) {
            emgCard.addView(
                ClaudeTheme.makeTerracottaButton(this, "立即提交紧急回执解锁条例").apply {
                    setOnClickListener { WindowOverlayGuard.showEmergencyReceiptOverlay(this@MainActivity, pendingRec) }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
        }
        val qRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        qRow1.addView(
            ClaudeTheme.makeStoneButton(this, false, "粘贴导入题库").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { showQuizImportPasteDialog() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        qRow1.addView(
            ClaudeTheme.makeStoneButton(this, false, "选 .txt/.json 导入").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    runCatching { startActivityForResult(intent, REQ_PICK_QUIZ_FILE) }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        emgCard.addView(qRow1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        val qRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        qRow2.addView(
            ClaudeTheme.makeStoneButton(this, false, "复制让 Gemini 出题提示词").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setOnClickListener {
                    val prompt = "请基于我近期行测/申论/软工薄弱点，出 10 道高质量四选一选择题，直接以 JSON 数组格式输出，字段包含 题型、题干、选项(A/B/C/D数组)、答案(单字母)、解析，供我直接导入语锚本地题库。"
                    (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("Gemini出题提示词", prompt))
                    Toast.makeText(this@MainActivity, "已复制出题提示词，可在 Gemini 生成后粘贴导入", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(6) },
        )
        qRow2.addView(
            ClaudeTheme.makeTerracottaButton(this, "练 5 题 (+3m)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, QuizGateActivity::class.java).apply {
                        putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 5)
                    })
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        emgCard.addView(qRow2)
        contentCol.addView(emgCard)

        // 4. Three-Tier App Classification & WorkProfile Card
        val tierCard = ClaudeTheme.makePorcelainCard(this)
        tierCard.addView(ClaudeTheme.makeSectionTitle(this, false, "三类应用归类（含 Obsidian / Notion / QQ邮箱）"))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "1", "一类 · 学习工作白名单 (${YumaoPrefs.studyToolPackages(this).size} 个)", "全天候放行；播学习视频自动触发 Gemini Live 音频互斥") {
                showTierMultiPicker("一类 · 学习工作白名单", YumaoPrefs.studyToolPackages(this)) {
                    YumaoPrefs.setStudyToolPackages(this, it)
                    EntertainmentFreezeController.unsuspendSpecificPackages(this, it, "tier1_promote")
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "2", "二类 · 生活刚需限时类 (${YumaoPrefs.lifeUtilityPackages(this).size} 个)", "闲鱼/美团/淘宝/浏览器等 · 填办事契约或刷5题换限时") {
                showTierMultiPicker("二类 · 生活刚需限时类", YumaoPrefs.lifeUtilityPackages(this)) {
                    YumaoPrefs.setLifeUtilityPackages(this, it)
                    EntertainmentFreezeController.unsuspendSpecificPackages(this, it, "tier2_promote")
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "3", "三类 · 纯娱乐红区 (${YumaoPrefs.blacklistPackages(this).size} 个)", "踢回桌面 + 焦点拦截 · 须找 Gemini 裁决、刷题或走紧急条例") {
                showTierMultiPicker("三类 · 纯娱乐红区", YumaoPrefs.blacklistPackages(this), excludeConstitutional = true) {
                    YumaoPrefs.setBlacklistPackages(this, it)
                    EntertainmentFreezeController.freezeBlacklist(this, "tier_edit")
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "0", "追加第 0 层自定义永不锁应用 (${YumaoPrefs.extraSafePackages(this).size} 个)", "除自动枚举的输入法/系统应用外额外免锁") {
                showTierMultiPicker("追加第 0 层宪法保命应用", YumaoPrefs.extraSafePackages(this)) {
                    YumaoPrefs.setExtraSafePackages(this, it); renderAll()
                }
            },
        )
        contentCol.addView(tierCard)

        // 5. Core Guard Rules Switches + Recovery
        val ruleCard = ClaudeTheme.makePorcelainCard(this)
        ruleCard.addView(ClaudeTheme.makeSectionTitle(this, false, "调度核与防线开关"))
        fun addSwitch(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(2), dp(8), dp(2), dp(8))
            }
            val tCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            tCol.addView(ClaudeTheme.makeBodyText(this, false, "**$title**", 14f))
            tCol.addView(ClaudeTheme.makeMutedText(this, false, sub, 11.5f))
            row.addView(tCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Switch(this).apply { isChecked = checked; setOnCheckedChangeListener { _, v -> onChange(v) } })
            ruleCard.addView(row)
        }
        addSwitch("开启无障碍硬锁与智能分诊", "自动免疫输入法，三类娱乐强踢桌面防绕过", YumaoPrefs.a11yGuardEnabled(this)) {
            YumaoPrefs.setA11yGuardEnabled(this, it)
        }
        addSwitch("保持 Gemini Live / 随行视界底层常驻", "脱离伴航超 8s 自动拉回（一类网课视频自动让行）", YumaoPrefs.companionEnforced(this)) {
            YumaoPrefs.setCompanionEnforced(this, it)
            if (it) YumaoPrefs.setLastCompanionSeenWallMs(this, System.currentTimeMillis())
        }
        addSwitch("连续撞锁 3 次触发 3m 静默翻转", "防反复试探：冷静 3 分钟后解限", YumaoPrefs.silentFlip3mEnabled(this)) {
            YumaoPrefs.setSilentFlip3mEnabled(this, it)
        }
        addSwitch("显示边缘随行玻璃胶囊", "实时显示 12 字焦点、Live/互斥色点与收割入口", YumaoPrefs.floatingCapsuleEnabled(this)) {
            YumaoPrefs.setFloatingCapsuleEnabled(this, it)
            if (it) WindowOverlayGuard.showOrUpdateCapsule(this) else WindowOverlayGuard.dismissCapsule()
        }
        addSwitch("彻底静音防乱播 TTS", "推荐开启：平时不念经，仅保留保活必要声效", !YumaoPrefs.voiceBroadcastEnabled(this)) { quiet ->
            YumaoPrefs.setVoiceBroadcastEnabled(this, !quiet)
        }

        val recRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        recRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "Tailscale & 总库").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { startActivity(Intent(this@MainActivity, ToolHubActivity::class.java)) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        recRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "一键解冻救命").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener {
                    EntertainmentFreezeController.unfreezeAllForRecovery(this@MainActivity, "manual_recover") { _, m ->
                        main.post { Toast.makeText(this@MainActivity, m, Toast.LENGTH_LONG).show() }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        ruleCard.addView(recRow)
        contentCol.addView(ruleCard)
    }

    private fun showQuizImportPasteDialog() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "粘贴导入本地题库", "支持 JSON 数组或 1. / A. B. C. D. 文本题库") { col, d ->
            val bankEt = ClaudeTheme.makeEditText(this, false, "题库名称（如：资料分析错题集）").apply { setText("自定义强化题库") }
            val bodyEt = ClaudeTheme.makeEditText(this, false, "粘贴题目正文或 JSON…").apply { minLines = 5 }
            col.addView(bankEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            col.addView(bodyEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "解析并写入本地题库").apply {
                    setOnClickListener {
                        val bName = bankEt.text.toString().trim().ifBlank { "用户导入题库" }
                        val res = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LocalQuizImporter.importQuestions(bodyEt.text.toString(), bName)
                        if (res.questions.isEmpty()) {
                            Toast.makeText(this@MainActivity, "未能识别有效选择题（请检查选项和答案格式）", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        YumaoDb.get(this@MainActivity).upsertQuizQuestions(res.bankName, res.questions)
                        d.dismiss()
                        Toast.makeText(this@MainActivity, "成功导入 ${res.questions.size} 道题到「${res.bankName}」", Toast.LENGTH_LONG).show()
                        renderAll()
                    }
                },
            )
        }.show()
    }

    // ==================== Global Command Drawer, Slices, StarMap & Helpers ====================

    private fun showGlobalCommandDrawer() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "⌘ 语锚 · Gemini 零脑力调度台", "脑子空白/看视频/有变数时直接按 1 下") { col, dialog ->
            fun makeCmdTile(iconRes: Int, tint: Int, title: String, sub: String, onClick: () -> Unit): LinearLayout =
                ClaudeTheme.makePorcelainCard(this).apply {
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    MotionKit.attachSpringPress(this, 0.96f)
                    setOnClickListener { dialog.dismiss(); onClick() }
                    addView(ClaudeTheme.makeCeramicIconWell(this@MainActivity, iconRes, tint), LinearLayout.LayoutParams(dp(34), dp(34)).apply { bottomMargin = dp(8) })
                    addView(
                        TextView(this@MainActivity).apply {
                            text = title
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                            typeface = ClaudeTheme.thickTitleTypeface()
                            setTextColor(ClaudeTheme.inkPrimary(false))
                        },
                    )
                    addView(ClaudeTheme.makeMutedText(this@MainActivity, false, sub, 11f).apply { setPadding(0, dp(2), 0, 0) })
                }

            val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row1.addView(
                makeCmdTile(R.drawable.ic_v10_live, ClaudeTheme.signalAccent(), "脑子空白求起手", "带账本进 Gemini 定 12 字焦点") {
                    GeminiLiveProbe.copyContextAndLaunchGemini(this, "脑子空白不知道从哪动手，请结合客观用时只给 1 个最小物理动作")
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
            )
            row1.addView(
                makeCmdTile(R.drawable.ic_v10_screen, Color.parseColor("#0D7D8C"), "看视频申请互斥", "请求 B站/网课 【语锚调度】 放行") {
                    GeminiLiveProbe.copyContextAndLaunchGemini(this, "准备看学习视频或网课，请用 【语锚调度】 批音频互斥与具体放行时长")
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            col.addView(row1)

            val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row2.addView(
                makeCmdTile(R.drawable.ic_v10_radar, ClaudeTheme.vermilion(), "突发家事改规则", "不死扛固定条文，让大模型重排") {
                    GeminiLiveProbe.copyContextAndLaunchGemini(this, "家里/现实突发变动，请动态调整今天计划与 【语锚调度】 权限")
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
            )
            row2.addView(
                makeCmdTile(R.drawable.ic_v10_verify, ClaudeTheme.sapphire(), "收割 Gemini 决定", "自动抓屏/剪贴板 1 键落地") {
                    val order = AnchorA11yService.harvestNow(this) ?: run {
                        val clip = (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                            ?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
                        GeminiBridgeParser.parseDispatchOrder(clip)
                    }
                    if (order != null) WindowOverlayGuard.showHarvestConfirmOverlay(this, order)
                    else Toast.makeText(this, "暂未检测到新的【语锚调度】指令", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            col.addView(row2)

            col.addView(ClaudeTheme.makeHairlineDivider(this, false))
            col.addView(ClaudeTheme.makeIndexedRowItem(this, false, "05", "5 大定向汇报路由器直投 Gemini", "排班单 / 15m验收 / 山丘攻坚 / 清淤 / 行为审计") {
                dialog.dismiss()
                showFiveRoutersSheet()
            })
            col.addView(ClaudeTheme.makeHairlineDivider(this, false))
            col.addView(ClaudeTheme.makeIndexedRowItem(this, false, "06", "切换瓷感护眼 3 档色温", "冷瓷 / 浅宣暖 / 薄雾青") {
                dialog.dismiss()
                ClaudeTheme.showEyeThemeSheet(this)
            })
            col.addView(ClaudeTheme.makeHairlineDivider(this, false))
            col.addView(ClaudeTheme.makeIndexedRowItem(this, false, "07", "打开深度工具总库 (Tailscale / API / 战役)", "保留全套低频高阶设定") {
                dialog.dismiss()
                startActivity(Intent(this, ToolHubActivity::class.java))
            })
        }.show()
    }

    // ==================== V13 Focused Department, Router, Hill Chart & Weak-API Helpers ====================

    private fun showDepartmentSheet(deptIndex: Int) {
        val db = YumaoDb.get(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        when (deptIndex) {
            0 -> ClaudeTheme.makeBottomSheetDialog(this, "01 · 信息收集部 & 72h 现实排雷", "碎片入库每条 ≥10字奖 +1m（日封顶10m），不打断主线") { col, d ->
                val urgent = db.listOpenRealTasks(8)
                val frags = db.listMemories(kindFilter = "fragment", limit = 10).filterNot { it.resolved }
                col.addView(ClaudeTheme.makeBodyText(this, false, "**72h 现实硬死线 (${urgent.size})**：\n" + urgent.take(4).joinToString("\n") { "• ${it.title} [${it.dueLabel}] -> ${it.firstStep}" }.ifBlank { "• 暂无挂起现实死线" }, 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
                col.addView(ClaudeTheme.makeBodyText(this, false, "**未整理碎碎念 (${frags.size})**：\n" + frags.take(5).joinToString("\n") { "• ${it.title}" }.ifBlank { "• 今日碎片清零" }, 12.5f).apply { setPadding(0, 0, 0, dp(12)) })
                col.addView(ClaudeTheme.makeTerracottaButton(this, "随手丢 1 条碎碎念 (+1m 代币)").apply { setOnClickListener { d.dismiss(); WindowOverlayGuard.showQuickInboxDumpOverlay(this@MainActivity) } }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                col.addView(ClaudeTheme.makeStoneButton(this, false, "一键投送「④ 信息清淤与排雷单」给 Gemini").apply { setOnClickListener { d.dismiss(); GeminiLiveProbe.dispatchToGeminiViaRouter(this@MainActivity, ContextRouterKind.INBOX_CLEAR) } })
            }.show()
            1 -> ClaudeTheme.makeBottomSheetDialog(this, "02 · 谋划攻坚部 (Shape Up WIP≤2)", "区分上坡破盲区与下坡猛推量，留存 10s 恢复断点") { col, d ->
                val hills = YumaoPrefs.campaignHillMetaList(this)
                hills.forEach { h ->
                    col.addView(
                        ClaudeTheme.makeIndexedRowItem(this, false, "${h.hillPos}%", h.name, "${h.zoneLabel()} · 断点：${h.lastBreakpoint10s}") {
                            d.dismiss()
                            showHillCampaignEditorSheet(h)
                        },
                    )
                    col.addView(ClaudeTheme.makeHairlineDivider(this, false))
                }
                col.addView(ClaudeTheme.makeTerracottaButton(this, "一键投送「③ 谋划攻坚单」给 Gemini 破盲区").apply {
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setOnClickListener {
                        d.dismiss()
                        GeminiLiveProbe.dispatchToGeminiViaRouter(this@MainActivity, ContextRouterKind.CAMPAIGN_HILL)
                    }
                })
            }.show()
            2 -> ClaudeTheme.makeBottomSheetDialog(this, "03 · 统筹排班部 (15m 接力与协商)", "队列 <2 块即亮待补全；外脑排班后可用弱API一秒切入") { col, d ->
                val slices = db.ensureDefaultTodaySlicesIfEmpty()
                slices.take(6).forEachIndexed { i, s ->
                    if (i > 0) col.addView(ClaudeTheme.makeHairlineDivider(this, false))
                    col.addView(ClaudeTheme.makeIndexedRowItem(this, false, if (s.status == "done") "✓" else "0${i + 1}", s.title, "${s.durationMin}m · ${WorkProfile.fromCode(s.workProfileCode).label}") {
                        d.dismiss(); showSliceEditorDialog(s)
                    })
                }
                col.addView(ClaudeTheme.makeTerracottaButton(this, "调「有界计划协商器」(仅限3种合法改判)").apply {
                    setOnClickListener {
                        d.dismiss()
                        WindowOverlayGuard.showBoundedNegotiatorOverlay(this@MainActivity) { main.post { renderAll() } }
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(8) })
                col.addView(ClaudeTheme.makeStoneButton(this, false, "粘贴 Gemini 回复 · 弱API提取为切片队列").apply {
                    setOnClickListener {
                        d.dismiss(); showWeakApiSliceImportDialog()
                    }
                })
            }.show()
            else -> ClaudeTheme.makeBottomSheetDialog(this, "04 · 行为审计部 & 防空聊体检", "对照客观 4 栏用时与挑战码记录，拒绝只聊不干") { col, d ->
                val usage = db.summarizeDays(1).firstOrNull()
                val chatStart = YumaoPrefs.continuousGeminiChatStartWallMs(this)
                val contMin = if (chatStart > 0L) ((System.currentTimeMillis() - chatStart) / 60_000L).toInt().coerceAtLeast(0) else 0
                val audit = ChallengeTaintEngine.auditEmptyAiChat(usage?.aiMin ?: 0, (usage?.studyMin ?: 0) + (db.countTodayVerificationUnits().first * 10), contMin)
                col.addView(ClaudeTheme.makePillBadge(this, false, audit.nudgeMessage, if (audit.redLight) ClaudeTheme.vermilion() else ClaudeTheme.signalAccent()), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
                col.addView(ClaudeTheme.makeTerracottaButton(this, "一键投送「⑤ 行为审计汇报单」给 Gemini").apply {
                    setOnClickListener {
                        d.dismiss()
                        GeminiLiveProbe.dispatchToGeminiViaRouter(this@MainActivity, ContextRouterKind.BEHAVIOR_AUDIT)
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                col.addView(ClaudeTheme.makeStoneButton(this, false, "打开 6 相位与全强化弹窗演练台").apply {
                    setOnClickListener {
                        d.dismiss(); showLifecycleAndPopupRehearsalSheet()
                    }
                })
            }.show()
        }
    }

    private fun showFiveRoutersSheet() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "5 大定向简报路由器 · 精准喂给 Gemini", "只传当前动作所需高信噪比上下文，不喂整座知识库") { col, d ->
            ContextRouterKind.entries.forEachIndexed { idx, kind ->
                if (idx > 0) col.addView(ClaudeTheme.makeHairlineDivider(this, false))
                col.addView(
                    ClaudeTheme.makeIndexedRowItem(this, false, "0${idx + 1}", kind.title, kind.subtitle) {
                        d.dismiss()
                        val attachPic = kind == ContextRouterKind.VERIFY_15M
                        val (_, msg) = GeminiLiveProbe.dispatchToGeminiViaRouter(this, kind, attachLatestScreenshot = attachPic)
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    },
                )
            }
        }.show()
    }

    private fun showWeakApiSliceImportDialog() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "弱白盒秘书 · 把 Gemini 排班切成 15m 队列", "粘贴 Gemini 刚才发你的自然语言日程（或 JSON），直接压成可执行切片") { col, d ->
            val et = ClaudeTheme.makeEditText(this, false, "直接贴入 Gemini 给你的排班列表或对话…").apply { minLines = 5 }
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "解析并导入今日 15m 接力队列").apply {
                    setOnClickListener {
                        val raw = et.text.toString().trim()
                        if (raw.isEmpty()) return@setOnClickListener
                        YumaoApiAgent.parseGeminiReplyToRelaySlicesAsync(this@MainActivity, raw) { parsed, note ->
                            main.post {
                                if (parsed.isNotEmpty()) {
                                    val day = YumaoDb.todayKey()
                                    val now = System.currentTimeMillis()
                                    val rows = parsed.mapIndexed { idx, p ->
                                        PlanSliceRow(
                                            id = "sl_api_${now.toString(36)}_$idx",
                                            day = day,
                                            title = p.title,
                                            durationMin = p.durationMin,
                                            workProfileCode = p.profileCode,
                                            orderIndex = idx,
                                            createdAt = now + idx,
                                        )
                                    }
                                    YumaoDb.get(this@MainActivity).replaceTodaySlices(rows, day)
                                    d.dismiss()
                                    renderAll()
                                }
                                Toast.makeText(this@MainActivity, note, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                },
            )
        }.show()
    }

    private fun showDeskAnchorCheckInDialog() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val cfg = DeskAnchorConfig(YumaoPrefs.deskAnchorNfcUid(this), YumaoPrefs.deskAnchorCodeToken(this))
        ClaudeTheme.makeBottomSheetDialog(this, "实体书桌锚点打卡 (+5m)", "输入书桌视觉码 ${cfg.deskCodeToken} 或直接把手机贴向已绑定的书桌 NFC 标签") { col, d ->
            col.addView(DeskQrCardView(this).apply { setToken(cfg.deskCodeToken) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10) })
            val et = ClaudeTheme.makeNoPasteEditText(this, false, "输入书桌码 ${cfg.deskCodeToken}")
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "验证打卡并领 +5m 起步代币").apply {
                    setOnClickListener {
                        val res = ProactiveEscalatorEngine.verifyDeskCodeAndPhoto(cfg, et.text.toString(), hasFreshPhoto = false)
                        Toast.makeText(this@MainActivity, res.reason, Toast.LENGTH_LONG).show()
                        if (res.unlocked) {
                            val now = System.currentTimeMillis()
                            val day = YumaoDb.todayKey(now)
                            YumaoPrefs.clearEscalationState(this@MainActivity, now)
                            RefreezeAlarmReceiver.cancelEscalationTick(this@MainActivity)
                            YumaoPrefs.addBreakBankMinutes(this@MainActivity, res.bonusMin)
                            YumaoPrefs.addTodayEarnedTokenMin(this@MainActivity, day, res.bonusMin)
                            RefreezeAlarmReceiver.scheduleStillWorkingCheckAlarm(this@MainActivity, YumaoPrefs.pinnedFocusAnchor12(this@MainActivity), now)
                            d.dismiss()
                            renderAll()
                        }
                    }
                },
            )
        }.show()
    }

    private fun showHillCampaignEditorSheet(meta: CampaignHillMeta) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "山丘坐标 · ${meta.name}", "0-50% 破未知盲区；51-100% 下坡猛推量；随时记下 10s 恢复断点") { col, d ->
            var curPos = meta.hillPos
            val posTv = ClaudeTheme.makeBodyText(this, false, "当前山丘位置：${meta.copy(hillPos = curPos).zoneLabel()}", 13.5f)
            col.addView(posTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            val stepRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(10)) }
            listOf(-15 to "-15%回退", 10 to "+10%推进", 25 to "+25%过山顶").forEach { (delta, lbl) ->
                stepRow.addView(
                    ClaudeTheme.makeGhostChip(this, false, lbl) {
                        curPos = (curPos + delta).coerceIn(5, 98)
                        posTv.text = "当前山丘位置：${meta.copy(hillPos = curPos).zoneLabel()}"
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
                )
            }
            col.addView(stepRow)
            val blindEt = ClaudeTheme.makeEditText(this, false, "核心卡脖子盲区").apply { setText(meta.bottleneckAssumption) }
            val bpEt = ClaudeTheme.makeEditText(this, false, "10秒即可接上的物理恢复断点").apply { setText(meta.lastBreakpoint10s) }
            col.addView(blindEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            col.addView(bpEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "保存山丘坐标与10s断点").apply {
                    setOnClickListener {
                        YumaoPrefs.upsertCampaignHillMeta(
                            this@MainActivity,
                            meta.copy(
                                hillPos = curPos,
                                bottleneckAssumption = blindEt.text.toString().trim(),
                                lastBreakpoint10s = bpEt.text.toString().trim(),
                            ),
                        )
                        LifeLedgerExporter.autoExportTodayAsync(this@MainActivity)
                        d.dismiss()
                        renderAll()
                    }
                },
            )
        }.show()
    }

    private fun showRawMarkdownSheet(fname: String, body: String) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, fname, "自动同步至 Obsidian SAF 目录 / Yumao_Ledger/") { col, d ->
            val tv = TextView(this).apply {
                text = body
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(ClaudeTheme.inkBody(false))
                setTextIsSelectable(true)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = ClaudeTheme.ceramicRecessDrawable(this@MainActivity, 12, "#F2F4F8")
            }
            col.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(ClaudeTheme.makeTerracottaButton(this, "复制该主档").apply {
                setOnClickListener {
                    (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText(fname, body))
                    Toast.makeText(this@MainActivity, "已复制 $fname", Toast.LENGTH_SHORT).show()
                    d.dismiss()
                }
            })
        }.show()
    }

    private fun showMarkdownPreviewDialog(prefix: String) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val db = YumaoDb.get(this)
        val md = LifeLedgerModels.buildDailyMarkdown(
            day = prefix,
            entries = db.listLifeLedgerByPrefix(prefix, limit = 60),
            usageSummary = db.summarizeDays(1).firstOrNull(),
            liveMin = YumaoPrefs.todayLiveOnlineSec(this) / 60,
            studyPackages = YumaoPrefs.studyToolPackages(this).toSet(),
            utilityPackages = YumaoPrefs.lifeUtilityPackages(this).toSet(),
            entertainmentPackages = YumaoPrefs.blacklistPackages(this).toSet(),
            energyModeLabel = YumaoPrefs.activeWorkProfile(this).label,
        )
        ClaudeTheme.makeBottomSheetDialog(this, "$prefix · Obsidian Markdown 预览", "可直接复制或同步到手机 SAF 目录 / PC 端") { col, dialog ->
            val previewBox = TextView(this).apply {
                text = md
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(ClaudeTheme.inkBody(false))
                setTextIsSelectable(true)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#F4F5F8"))
                    setStroke(dp(1), Color.argb(18, 24, 28, 38))
                }
            }
            col.addView(previewBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "复制完整 Markdown").apply {
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("语锚 Obsidian 日报", md))
                        Toast.makeText(this@MainActivity, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    }
                },
            )
        }.show()
    }

    private fun showSliceEditorDialog(existing: PlanSliceRow?) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val db = YumaoDb.get(this)
        var pickedProf = WorkProfile.fromCode(existing?.workProfileCode ?: YumaoPrefs.activeWorkProfile(this).code)
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = if (existing == null) "新建 / 一刀切 10m 切片" else "修改计划切片",
            subtitle = "写清具体动手点；若总时长 > 10m 可点击一刀切分为多块 10m 积木",
        ) { col, dialog ->
            val titleEt = ClaudeTheme.makeEditText(this, false, "切片动作名称（例：资料分析第2篇前5题）").apply {
                if (existing != null) setText(existing.title)
            }
            val durEt = ClaudeTheme.makeEditText(this, false, "预计时长（分钟，如 10 或 30）").apply {
                setText((existing?.durationMin ?: 10).toString())
            }
            col.addView(titleEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            col.addView(durEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val profRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val pills = ArrayList<Pair<WorkProfile, TextView>>()
            WorkProfile.entries.forEach { wp ->
                val tv = TextView(this).apply {
                    text = wp.label.take(4)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(dp(9), dp(5), dp(9), dp(5))
                    setOnClickListener {
                        pickedProf = wp
                        pills.forEach { (p, v) ->
                            val sel = p == pickedProf
                            v.setTextColor(if (sel) Color.WHITE else ClaudeTheme.inkPrimary(false))
                            v.background = ClaudeTheme.buttonBackground(this@MainActivity, if (sel) ClaudeTheme.sapphire() else ClaudeTheme.softPillColor(false), ClaudeTheme.rippleTintColor(false), radiusDp = 999)
                        }
                    }
                }
                pills.add(wp to tv)
                profRow.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            }
            pills.firstOrNull { it.first == pickedProf }?.second?.performClick()
            col.addView(profRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "保存 / 自动拆成 10m 积木").apply {
                    setOnClickListener {
                        val t = titleEt.text.toString().trim()
                        if (t.length < 2) {
                            Toast.makeText(this@MainActivity, "请填写切片名称", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        val dur = durEt.text.toString().toIntOrNull()?.coerceIn(10, 60) ?: 10
                        if (existing != null && dur <= 15) {
                            db.upsertPlanSlice(existing.copy(title = t, durationMin = dur, workProfileCode = pickedProf.code))
                        } else {
                            if (existing != null) db.deletePlanSlice(existing.id)
                            RewardWheelAndSlices.splitInto10mSlices(t, dur, YumaoDb.todayKey(), pickedProf).forEach {
                                db.upsertPlanSlice(it)
                            }
                        }
                        dialog.dismiss()
                        renderAll()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
            if (existing != null) {
                val actRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                actRow.addView(
                    ClaudeTheme.makeStoneButton(this, false, if (existing.status == "done") "标为未完成" else "直接标已完成").apply {
                        setOnClickListener {
                            db.markPlanSliceDone(existing.id, existing.status != "done")
                            dialog.dismiss()
                            renderAll()
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
                )
                actRow.addView(
                    ClaudeTheme.makeStoneButton(this, false, "删除切片").apply {
                        setTextColor(ClaudeTheme.vermilion())
                        setOnClickListener {
                            db.deletePlanSlice(existing.id)
                            dialog.dismiss()
                            renderAll()
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
                col.addView(actRow)
            }
        }.show()
    }

    private fun showWorkProfilePicker() {
        val all = WorkProfile.entries
        val cur = YumaoPrefs.activeWorkProfile(this)
        AlertDialog.Builder(this)
            .setTitle("选择切片聚焦工作台（动态收窄白名单）")
            .setSingleChoiceItems(all.map { "${it.label} (${it.narrowedPackages.size.let { n -> if (n == 0) "全局/仅Live" else "${n}个专精" }})" }.toTypedArray(), all.indexOf(cur)) { d, which ->
                YumaoPrefs.setActiveWorkProfile(this, all[which])
                d.dismiss()
                renderAll()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun startSliceFocus(slice: PlanSliceRow?) {
        val prof = WorkProfile.fromCode(slice?.workProfileCode ?: YumaoPrefs.activeWorkProfile(this).code)
        val label = slice?.title ?: "15m 专项推进"
        val mins = (slice?.durationMin ?: 15).coerceIn(10, 45)
        val now = System.currentTimeMillis()
        YumaoPrefs.setActiveWorkProfile(this, prof)
        YumaoPrefs.setActiveFocusSliceId(this, slice?.id.orEmpty())
        YumaoPrefs.setActiveFocusSliceStarNodeId(this, slice?.linkedStarNodeId.orEmpty())
        val issued = ChallengeTaintEngine.issueChallengeCode(slice?.id ?: "manual_${now.toString(36)}", label, now)
        YumaoPrefs.setActiveChallengeState(this, issued)
        YumaoPrefs.clearEscalationState(this, now)
        RefreezeAlarmReceiver.cancelEscalationTick(this)
        EntertainmentFreezeController.freezeBlacklist(this, "slice_focus")
        MicroBlockService.startOrResume(this, mins, label)
        startActivity(
            Intent(this, FocusLockActivity::class.java).apply {
                putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, mins)
                putExtra(FocusLockActivity.EXTRA_GOAL_LABEL, label)
                putExtra(FocusLockActivity.EXTRA_AUTO_FREEZE, true)
            },
        )
    }

    private fun showFullscreenStarMapDialog() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val db = YumaoDb.get(this)
        val dialog = Dialog(this, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        var selectedNode: StarNode? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(PorcelainTokens.XUAN_STARMAP_TOP))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
        }
        lateinit var starView: WanshimingStarMapView
        topBar.addView(ClaudeTheme.makeGhostChip(this, false, "收起") { dialog.dismiss() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        topBar.addView(ClaudeTheme.makeDisplayTitle(this, false, "万世铭 · 规划星图", 18f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(ClaudeTheme.makeGhostChip(this, false, "居中") { starView.resetViewport() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        topBar.addView(ClaudeTheme.makeGhostChip(this, false, "+ 新星") {
            showAddStarNodeDialog { dialog.dismiss(); showFullscreenStarMapDialog(); renderAll() }
        })
        root.addView(topBar)

        val inspectorCard = ClaudeTheme.makePorcelainCard(this)
        val inspectorTv = ClaudeTheme.makeBodyText(this, false, "单指拖动、双指缩放，轻点任意星点可拆 10m 切片、直进验收或镌刻。", 13f)
        inspectorCard.addView(inspectorTv)

        val actionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, dp(10), 0, 0)
        }
        inspectorCard.addView(actionBar)

        fun refreshInspector(n: StarNode) {
            selectedNode = n
            inspectorTv.text = "【${n.status.label}】${n.title}\n硬验收：${n.verifiedCount} 格  ·  Live 伴航：${n.liveMinutes}m  ·  Obsidian：${n.obsidianPath}"
            actionBar.visibility = View.VISIBLE
            actionBar.removeAllViews()
            actionBar.addView(
                ClaudeTheme.makeGhostChip(this, false, "拆 10m 切片") {
                    val row = PlanSliceRow(
                        id = "sl_star_${System.currentTimeMillis().toString(36)}",
                        day = YumaoDb.todayKey(),
                        title = n.title.take(36),
                        durationMin = 10,
                        workProfileCode = WorkProfile.GENERAL_STUDY.code,
                        linkedStarNodeId = n.id,
                    )
                    db.upsertPlanSlice(row)
                    Toast.makeText(this, "已挂载到今日「此刻」切片台", Toast.LENGTH_SHORT).show()
                    renderAll()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) },
            )
            actionBar.addView(
                ClaudeTheme.makeGhostChip(this, false, "关联硬验收") {
                    dialog.dismiss()
                    startActivity(
                        Intent(this, VerificationSubmitActivity::class.java).apply {
                            putExtra(VerificationSubmitActivity.EXTRA_TARGET_STAR_ID, n.id)
                            putExtra(VerificationSubmitActivity.EXTRA_PREFILL_NOTE, n.title)
                        },
                    )
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) },
            )
            actionBar.addView(
                ClaudeTheme.makeGhostChip(this, false, "切镌刻态") {
                    val cur = selectedNode ?: return@makeGhostChip
                    val nextStatus = when (cur.status) {
                        StarNodeStatus.PENDING -> StarNodeStatus.IN_PROGRESS
                        StarNodeStatus.IN_PROGRESS -> StarNodeStatus.ENGRAVED
                        StarNodeStatus.ENGRAVED -> StarNodeStatus.PENDING
                    }
                    val updated = cur.copy(status = nextStatus)
                    db.upsertStarNode(updated)
                    starView.bind(db.listStarNodes()) { tapped -> refreshInspector(tapped) }
                    refreshInspector(updated)
                    renderAll()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
        }

        starView = WanshimingStarMapView(this).apply {
            bind(db.listStarNodes()) { n -> refreshInspector(n) }
        }
        root.addView(starView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(inspectorCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(14), dp(8), dp(14), dp(14)) })

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.parseColor(PorcelainTokens.XUAN_STARMAP_TOP)))
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        }
        dialog.show()
    }

    private fun showAddStarNodeDialog(onCreated: () -> Unit) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "新增长期规划星点", "将挂载到「万世铭」外环星轨，随 10m 验收逐步镌刻点亮") { col, d ->
            val et = ClaudeTheme.makeEditText(this, false, "节点名称（如：完成全部申论大作文框架）")
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "镌刻入星图").apply {
                    setOnClickListener {
                        val title = et.text.toString().trim()
                        if (title.length >= 2) {
                            val angle = ((System.currentTimeMillis() / 17L) % 360L).toFloat()
                            YumaoDb.get(this@MainActivity).upsertStarNode(
                                StarNode(
                                    id = "star_${System.currentTimeMillis().toString(36)}",
                                    title = title.take(24),
                                    ringLayer = 2,
                                    angleDeg = angle,
                                    radiusRatio = 0.39f,
                                    status = StarNodeStatus.IN_PROGRESS,
                                    obsidianPath = "Yumao_Ledger/",
                                    parentId = "star_polaris",
                                ),
                            )
                            d.dismiss()
                            onCreated()
                        }
                    }
                },
            )
        }.show()
    }

    private fun showEntertainmentWithdrawDialog() {
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        val inStudy = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this).shouldKeepLocked
        if (inStudy) {
            val blocked = RelayQueueAndNegotiator.evaluateTokenSpend(bal, 10, inStudyWindow = true, targetPkg = "preview")
            Toast.makeText(this, blocked.reason, Toast.LENGTH_LONG).show()
            return
        }
        if (bal < BreakBankPolicy.MIN_WITHDRAW_MIN) {
            Toast.makeText(this, "放风存款不足 5m（当前 ${bal}m），先去抽张奖励卡或做 1 格硬验收吧", Toast.LENGTH_LONG).show()
            return
        }
        val pkgs = YumaoPrefs.blacklistPackages(this)
        if (pkgs.isEmpty()) {
            Toast.makeText(this, "三类娱乐名单为空", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = pkgs.map { resolveAppLabel(it) to it }
        AlertDialog.Builder(this)
            .setTitle("选择唯一放风娱乐 App（余额 ${bal}m，到点强力收回）")
            .setItems(labels.map { it.first }.toTypedArray()) { _, which ->
                val (label, pkg) = labels[which]
                val spendDec = RelayQueueAndNegotiator.evaluateTokenSpend(
                    balanceMin = bal,
                    requestedMin = minOf(10, bal),
                    inStudyWindow = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this).shouldKeepLocked,
                    targetPkg = pkg,
                )
                if (!spendDec.allowed) {
                    Toast.makeText(this, spendDec.reason, Toast.LENGTH_LONG).show()
                    return@setItems
                }
                YumaoPrefs.addBreakBankMinutes(this, -spendDec.grantedMin)
                EntertainmentFreezeController.grantTimedPassForApp(this, pkg, label, spendDec.grantedMin, "entertainment", "存款放风")
                Toast.makeText(this, "已放行「$label」${spendDec.grantedMin}分钟", Toast.LENGTH_LONG).show()
                renderAll()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showTierMultiPicker(
        title: String,
        currentSelection: List<String>,
        excludeConstitutional: Boolean = false,
        onSaved: (List<String>) -> Unit,
    ) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val pm = packageManager
        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= 33) pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.getInstalledApplications(0)
        }.getOrNull().orEmpty()
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != packageName }
            .filterNot { excludeConstitutional && AppTierGuardEngine.isConstitutionalPackage(it.packageName, packageName) }
            .map { ai ->
                val lbl = runCatching { pm.getApplicationLabel(ai).toString() }.getOrNull().orEmpty().ifBlank { ai.packageName }
                Triple(lbl, ai.packageName, "$lbl ${ai.packageName}".lowercase())
            }
            .sortedBy { it.first.lowercase() }

        val curSet = currentSelection.toMutableSet()
        var filterSelectedOnly = false
        var searchQuery = ""

        ClaudeTheme.makeBottomSheetDialog(this, title, "可搜索应用名或包名，已选 ${curSet.size} 款") { col, dialog ->
            val searchEt = ClaudeTheme.makeEditText(this, false, "搜索应用名称或包名（如 闲鱼 / 粉笔 / 抖音）")
            col.addView(searchEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            lateinit var allChip: TextView
            lateinit var selChip: TextView
            val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

            fun rebuildList() {
                listCol.removeAllViews()
                allChip.setTextColor(if (!filterSelectedOnly) Color.WHITE else ClaudeTheme.inkPrimary(false))
                allChip.background = ClaudeTheme.buttonBackground(this, if (!filterSelectedOnly) ClaudeTheme.sapphire() else ClaudeTheme.softPillColor(false), ClaudeTheme.rippleTintColor(false), radiusDp = 999)
                selChip.text = "仅看已选 (${curSet.size})"
                selChip.setTextColor(if (filterSelectedOnly) Color.WHITE else ClaudeTheme.inkPrimary(false))
                selChip.background = ClaudeTheme.buttonBackground(this, if (filterSelectedOnly) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(false), ClaudeTheme.rippleTintColor(false), radiusDp = 999)

                val q = searchQuery.trim().lowercase()
                val shown = installed.filter { (_, pkg, haystack) ->
                    (!filterSelectedOnly || pkg in curSet) && (q.isEmpty() || haystack.contains(q))
                }.take(80)
                if (shown.isEmpty()) {
                    listCol.addView(ClaudeTheme.makeMutedText(this, false, "未找到匹配的应用", 12.5f).apply { setPadding(dp(4), dp(12), dp(4), dp(12)) })
                    return
                }
                shown.forEach { (lbl, pkg, _) ->
                    val checked = pkg in curSet
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(9), dp(10), dp(9))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(12).toFloat()
                            setColor(if (checked) Color.parseColor(PorcelainTokens.SIGNAL_SAGE_SOFT) else Color.parseColor("#F6F7FA"))
                            setStroke(dp(1), Color.argb(if (checked) 56 else 18, 24, 28, 38))
                        }
                        setOnClickListener {
                            if (pkg in curSet) curSet.remove(pkg) else curSet.add(pkg)
                            rebuildList()
                        }
                    }
                    val txtCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    txtCol.addView(ClaudeTheme.makeBodyText(this, false, "**$lbl**", 13.5f))
                    txtCol.addView(ClaudeTheme.makeMutedText(this, false, pkg, 10.5f))
                    row.addView(txtCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(ClaudeTheme.makePillBadge(this, false, if (checked) "已选" else "未选", if (checked) ClaudeTheme.signalAccent() else ClaudeTheme.inkMuted(false)))
                    listCol.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
            }

            allChip = TextView(this).apply {
                text = "全部 (${installed.size})"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener { filterSelectedOnly = false; rebuildList() }
            }
            selChip = TextView(this).apply {
                text = "仅看已选 (${curSet.size})"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener { filterSelectedOnly = true; rebuildList() }
            }
            filterRow.addView(allChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            filterRow.addView(selChip)
            col.addView(filterRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

            val listScroll = ScrollView(this).apply {
                addView(listCol)
            }
            col.addView(listScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(300)).apply { bottomMargin = dp(10) })

            searchEt.addTextChangedListener(
                object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        searchQuery = s?.toString().orEmpty()
                        rebuildList()
                    }
                    override fun afterTextChanged(s: Editable?) = Unit
                },
            )
            rebuildList()

            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "保存名单并生效").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        onSaved(curSet.toList())
                    }
                },
            )
        }.show()
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND) return
        if (!incoming.type.orEmpty().startsWith("text/")) return
        val raw = incoming.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (raw.isEmpty()) return
        incoming.action = Intent.ACTION_VIEW
        val db = YumaoDb.get(this)
        val qs = LifeLedgerModels.parseProactiveQuestionsFromText(raw)
        qs.forEach { db.addProactiveQuestion(it, "gemini_share") }
        val parsed = GeminiBridgeParser.parseSharedText(raw)
        if (parsed.dispatchOrder != null) {
            WindowOverlayGuard.showHarvestConfirmOverlay(this, parsed.dispatchOrder)
            renderAll()
            return
        }
        val guard = HardVerificationEngine.guardExternalDirective(parsed.directive, raw)
        if (!guard.allowed) {
            Toast.makeText(this, guard.reason, Toast.LENGTH_LONG).show()
            renderAll()
            return
        }
        parsed.directive?.let { YumaoApiAgent.executeDirective(this, it) }
        parsed.schedulePatch?.let { YumaoPrefs.saveSchedulePolicy(this, it.applyTo(YumaoPrefs.schedulePolicy(this))) }
        parsed.customTasks.forEach { db.upsertCustomTaskSource(it) }
        parsed.extractedRealTasks.forEach { db.addRealWorldTask(it) }
        LifeLedgerExporter.autoExportTodayAsync(this)
        Toast.makeText(this, "已通过单向防火墙审核并写入长期档案", Toast.LENGTH_LONG).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_OBSIDIAN_TREE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val flags = (data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
                .let { if (it == 0) Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION else it }
            runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
            YumaoPrefs.setObsidianSafTreeUri(this, uri.toString())
            LifeLedgerExporter.autoExportTodayAsync(this) { status ->
                main.post { Toast.makeText(this@MainActivity, status, Toast.LENGTH_LONG).show(); renderAll() }
            }
        } else if (requestCode == REQ_PICK_QUIZ_FILE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val text = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            val res = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LocalQuizImporter.importQuestions(text, "本地文件题库")
            if (res.questions.isNotEmpty()) {
                YumaoDb.get(this).upsertQuizQuestions(res.bankName, res.questions)
                Toast.makeText(this, "已导入 ${res.questions.size} 道题到「${res.bankName}」", Toast.LENGTH_LONG).show()
                renderAll()
            } else {
                Toast.makeText(this, "未在所选文件中识别到有效选择题", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun resolveAppLabel(pkg: String): String = runCatching {
        val ai = if (Build.VERSION.SDK_INT >= 33) packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        else @Suppress("DEPRECATION") packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(ai).toString()
    }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7001)
        }
    }

    companion object {
        private const val TAB_NOW = 0
        private const val TAB_ARCHIVE = 1
        private const val TAB_SHIELD = 2
        private const val GRAN_DAY = 0
        private const val GRAN_MONTH = 1
        private const val GRAN_YEAR = 2
        private const val REQ_PICK_OBSIDIAN_TREE = 9001
        private const val REQ_PICK_QUIZ_FILE = 9002
    }
}
