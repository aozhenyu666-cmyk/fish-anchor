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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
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
    private var liveWaveRef: LiveWaveformView? = null
    private var liveRingRef: KeepaliveRingView? = null
    private var liveHwTvRef: TextView? = null
    private var liveMinTvRef: TextView? = null
    private var shieldWatchdogTvRef: TextView? = null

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
        RefreezeAlarmReceiver.scheduleNextNightReminder(this)
        if (YumaoPrefs.nextProactivePopupWallMs(this) <= System.currentTimeMillis()) {
            RefreezeAlarmReceiver.scheduleNextProactivePopup(this)
        }
        AnchorGuardianService.startIfEnabled(this)
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)
        selectedCalDayKey = YumaoDb.todayKey()

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val frame = android.widget.FrameLayout(this).apply {
            background = ClaudeTheme.canvasGradientDrawable()
        }

        // Scrollable L0 Viewport
        contentCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(104))
        }
        frame.addView(
            ScrollView(this).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                addView(contentCol)
            },
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        // Bottom Liquid-Glass 3-Tab Pill + Right Floating Command Orb
        val dockWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        val glassDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ClaudeTheme.liquidGlassDrawable(this@MainActivity, 28)
            elevation = dp(8).toFloat()
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        listOf(
            Triple(TAB_NOW, "此刻", R.drawable.ic_v10_now),
            Triple(TAB_ARCHIVE, "档案", R.drawable.ic_v10_archive),
            Triple(TAB_SHIELD, "防线", R.drawable.ic_v10_shield),
        ).forEach { (tabId, label, iconRes) ->
            val tabCell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(7), dp(8), dp(7))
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
        dockWrap.addView(glassDock, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) })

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
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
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
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)
        WindowOverlayGuard.showOrUpdateCapsule(this)
        renderAll()
        main.removeCallbacks(telemetryTicker)
        main.postDelayed(telemetryTicker, 2_000L)
    }

    override fun onPause() {
        main.removeCallbacks(telemetryTicker)
        AnchorA11yService.ownUiResumed = false
        super.onPause()
    }

    private fun refreshLiveTelemetryInPlace() {
        val now = System.currentTimeMillis()
        val hw = AnchorLiveSignalSensor.collectSync(this)
        val liveActive = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera || AnchorA11yService.latestGuidedVisionOverlay
        AnchorA11yService.latestLiveOnline = liveActive

        liveWaveRef?.setLiveActive(liveActive)
        liveRingRef?.let { ring ->
            val lastHb = YumaoPrefs.lastHeartbeatSpokenWallMs(this)
            val secSince = if (lastHb > 0L) ((now - lastHb) / 1000L).toInt() else 18
            ring.setProgress((90 - secSince.mod(90)).coerceIn(0, 90), liveActive)
        }
        liveHwTvRef?.let { tv ->
            val hwLine = listOf(
                "麦" to hw.effectiveMicOrVoice,
                "屏" to hw.effectiveScreenShare,
                "镜" to hw.effectiveCamera,
                "视界" to AnchorA11yService.latestGuidedVisionOverlay,
                "核" to hw.shizukuKernelUsed,
            ).joinToString(" ") { (k, on) -> "$k:${if (on) "在线" else "待"}" }
            val frontTag = AnchorA11yService.latestFrontPackage?.substringAfterLast('.')?.ifBlank { "无" } ?: "无"
            tv.text = "信号  $hwLine · 前台:$frontTag"
        }
        liveMinTvRef?.let { tv ->
            tv.text = "${YumaoPrefs.todayLiveOnlineSec(this) / 60}m"
        }
        shieldWatchdogTvRef?.let { tv ->
            val wdOn = AnchorA11yService.watchdogAlive
            val frontPkg = AnchorA11yService.latestFrontPackage.orEmpty().ifBlank { "等待采样" }
            val t3Count = YumaoPrefs.blacklistPackages(this).size
            tv.text = "2s巡检:${if (wdOn) "在线" else "未就绪"}  |  三类冻结池:${t3Count}款  |  最近前台:$frontPkg"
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

    // ==================== TAB 1: 此刻 ====================

    private fun renderNowTab(dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val a11yReady = AnchorA11yService.isEnabledInSettings(this)
        val overlayReady = RefreezeAlarmReceiver.canDrawOverlays(this)
        val notifReady = AnchorLiveNotifListener.isPermissionGranted(this)
        val (shizukuReady, _) = EntertainmentFreezeController.isShizukuReady()
        val readyCoreCount = listOf(a11yReady, overlayReady, notifReady).count { it }

        val enforced = YumaoPrefs.companionEnforced(this)
        val microRunning = YumaoPrefs.microBlockEndWallMs(this) > now
        val compMode = YumaoPrefs.companionMode(this)

        // 1. Vital Top Header + 3+1 Health Pill + 3-State Mode Pill
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(12))
        }
        val leftHead = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        leftHead.addView(ClaudeTheme.makeDisplayTitle(this, false, "语锚 v11", 20f))

        val permPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(4), dp(9), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.argb(18, 24, 28, 38))
            }
            setOnClickListener {
                currentTab = TAB_SHIELD
                renderAll()
            }
        }
        listOf(a11yReady, overlayReady, notifReady, shizukuReady).forEach { ok ->
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (ok) ClaudeTheme.signalAccent() else ClaudeTheme.warnAmber())
                }
            }
            permPill.addView(dot, LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(3) })
        }
        permPill.addView(ClaudeTheme.makeMutedText(this, false, "$readyCoreCount+1 通道", 10.5f).apply {
            setTextColor(ClaudeTheme.inkBody(false))
            setPadding(dp(3), 0, 0, 0)
        })
        leftHead.addView(permPill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        header.addView(leftHead, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        // Right 3-state switch capsule (`伴航` | `专注` | `静默`)
        val segWell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#E3E4EA"))
            }
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        val stateIdx = when {
            enforced -> 0
            microRunning -> 1
            else -> 2
        }
        listOf("伴航", "专注", "静默").forEachIndexed { idx, lbl ->
            val active = idx == stateIdx
            segWell.addView(
                TextView(this).apply {
                    text = lbl
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(if (active) ClaudeTheme.inkPrimary(false) else ClaudeTheme.inkBody(false))
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    if (active) {
                        background = GradientDrawable().apply {
                            cornerRadius = dp(11).toFloat()
                            setColor(Color.WHITE)
                        }
                    }
                    setOnClickListener {
                        when (idx) {
                            0 -> {
                                YumaoPrefs.setCompanionEnforced(this@MainActivity, true)
                                YumaoPrefs.setLastCompanionSeenWallMs(this@MainActivity, System.currentTimeMillis())
                                Toast.makeText(this@MainActivity, "已开启伴航维持（离开超 8s 弹窗抓回）", Toast.LENGTH_SHORT).show()
                            }
                            1 -> {
                                YumaoPrefs.setCompanionEnforced(this@MainActivity, false)
                                val topSlice = db.ensureDefaultTodaySlicesIfEmpty().firstOrNull { it.status == "open" }
                                startSliceFocus(topSlice)
                                return@setOnClickListener
                            }
                            else -> {
                                YumaoPrefs.setCompanionEnforced(this@MainActivity, false)
                                Toast.makeText(this@MainActivity, "已切至静默日常防线", Toast.LENGTH_SHORT).show()
                            }
                        }
                        renderAll()
                    }
                },
            )
        }
        header.addView(segWell)
        contentCol.addView(header)

        // 2. Swipeable Stacked Fan Hero Ticket Deck Slot (localized swaps, zero scroll reset)
        val heroSlot = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        heroSlotRef = heroSlot
        val swipeDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                    val startX = e1?.x ?: return false
                    val dx = e2.x - startX
                    val dy = e2.y - (e1.y)
                    if (abs(dx) > dp(42) && abs(dx) > abs(dy) * 1.25f) {
                        val dir = if (dx < 0) 1 else -1
                        swapHeroTicketSmooth(dir, dp)
                        return true
                    }
                    return false
                }
            },
        )
        heroSlot.setOnTouchListener { _, ev ->
            swipeDetector.onTouchEvent(ev)
            false
        }
        renderHeroDeckInto(heroSlot, dp)
        contentCol.addView(
            heroSlot,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            },
        )

        // 3. 2x2 Bento Thick-Card Command Grid
        val liveSec = YumaoPrefs.todayLiveOnlineSec(this)
        val quota = LiveCompanionEngine.computeTextQuota(liveSec, YumaoPrefs.todayGeminiTextUsedSec(this))
        val bankMin = YumaoPrefs.breakBankBalanceMin(this)
        val (unitsToday, _, _) = db.countTodayVerificationUnits()
        val defDec = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        val openSliceCnt = db.ensureDefaultTodaySlicesIfEmpty().count { it.status == "open" }

        fun makeBentoCard(
            tinted: Boolean,
            iconRes: Int,
            tintColor: Int,
            title: String,
            chip: String,
            bigValue: String,
            desc: String,
            onTap: () -> Unit,
        ): LinearLayout = ClaudeTheme.makePorcelainCard(this, tintedMist = tinted).apply {
            isClickable = true
            isFocusable = true
            MotionKit.attachSpringPress(this, 0.97f)
            setOnClickListener { onTap() }
            val top = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(ClaudeTheme.makeCeramicIconWell(this@MainActivity, iconRes, tintColor), LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) })
            top.addView(
                TextView(this@MainActivity).apply {
                    text = title
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(ClaudeTheme.inkBody(false))
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            top.addView(ClaudeTheme.makePillBadge(this@MainActivity, false, chip, tintColor))
            addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            addView(
                TextView(this@MainActivity).apply {
                    text = bigValue
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                    typeface = ClaudeTheme.monoBoldTypeface()
                    setTextColor(ClaudeTheme.inkPrimary(false))
                },
            )
            addView(ClaudeTheme.makeMutedText(this@MainActivity, false, desc, 11f).apply { setPadding(0, dp(3), 0, 0) })
        }

        val bentoRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bentoRow1.addView(
            makeBentoCard(
                tinted = true,
                iconRes = R.drawable.ic_v10_live,
                tintColor = ClaudeTheme.sapphire(),
                title = "存款与配额",
                chip = "支取",
                bigValue = "${bankMin}m",
                desc = "2:1文字 ${quota.remainingTextSec / 60}m · 点此支取放风",
            ) { showEntertainmentWithdrawDialog() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) },
        )
        bentoRow1.addView(
            makeBentoCard(
                tinted = false,
                iconRes = R.drawable.ic_v10_verify,
                tintColor = ClaudeTheme.signalAccent(),
                title = "1 段硬验收",
                chip = if (defDec.quotaMet) "达标" else "锁防中",
                bigValue = "$unitsToday/${defDec.targetUnits}",
                desc = "9m墙 · 随机抽查 · 点亮星图",
            ) { startActivity(Intent(this@MainActivity, VerificationSubmitActivity::class.java)) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        contentCol.addView(bentoRow1)

        val bentoRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bentoRow2.addView(
            makeBentoCard(
                tinted = false,
                iconRes = R.drawable.ic_v10_slice,
                tintColor = ClaudeTheme.sapphire(),
                title = "切片工作台",
                chip = "可编辑",
                bigValue = "${openSliceCnt} 块",
                desc = "点进新建 / 拆10m / 换台",
            ) {
                heroTicketIdx = 1
                heroSlotRef?.let { renderHeroDeckInto(it, dp) } ?: renderAll()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) },
        )
        bentoRow2.addView(
            makeBentoCard(
                tinted = false,
                iconRes = R.drawable.ic_v10_fragment,
                tintColor = ClaudeTheme.vermilion(),
                title = "主动奖励轮盘",
                chip = "+3~4m",
                bigValue = "抽 1 张",
                desc = "补计划/收情报/答追问拿时间",
            ) { WindowOverlayGuard.showRewardWheelOverlay(this@MainActivity) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        contentCol.addView(bentoRow2)

        // Interactive Overlay Rehearsal Strip
        val rehearsalCard = ClaudeTheme.makePorcelainCard(this)
        rehearsalCard.addView(ClaudeTheme.makeEyebrow(this, false, "主动触达 & 原生系统浮层实景演练"))
        val rRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "退出8s抓回" to { WindowOverlayGuard.showExitCatchBackOverlay(this@MainActivity, 9, compMode, "演练：离开伴航超 8 秒即弹此抓回卡") },
            "刚需3·5m" to { WindowOverlayGuard.showUtilityTimedPassOverlay(this@MainActivity, "com.taobao.idlefish", "闲鱼(演练)") },
            "防绕路截停" to { WindowOverlayGuard.showHoppingSniperOverlay(this@MainActivity, 6, "演练：3分钟内连续在多可用App间横跳") },
        ).forEachIndexed { idx, (lbl, act) ->
            rRow.addView(
                ClaudeTheme.makeStoneButton(this, false, lbl).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    setOnClickListener { act() }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx < 2) marginEnd = dp(6) },
            )
        }
        rehearsalCard.addView(rRow)
        contentCol.addView(rehearsalCard)

        MotionKit.staggerPorcelainEnter(listOf(heroSlot, bentoRow1, bentoRow2, rehearsalCard))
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
                val hwLine = listOf(
                    "麦" to hwSignals.effectiveMicOrVoice,
                    "屏" to hwSignals.effectiveScreenShare,
                    "镜" to hwSignals.effectiveCamera,
                    "视界" to AnchorA11yService.latestGuidedVisionOverlay,
                    "核" to hwSignals.shizukuKernelUsed,
                ).joinToString(" ") { (k, on) -> "$k:${if (on) "在线" else "待"}" }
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

        // 2. 「万世铭」Xuan-Paper Long-Term Constellation StarMap Preview Card
        val starCard = ClaudeTheme.makePorcelainCard(this)
        val starNodes = db.listStarNodes()
        val engravedCount = starNodes.count { it.status == StarNodeStatus.ENGRAVED }
        val starHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        starHead.addView(ClaudeTheme.makeCeramicIconWell(this, R.drawable.ic_v10_starmap, Color.parseColor(PorcelainTokens.GOLD_ENGRAVED)), LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(10) })
        val shTxt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        shTxt.addView(TextView(this).apply {
            text = "万世铭 · 长期规划星图"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(ClaudeTheme.inkPrimary(false))
        })
        shTxt.addView(ClaudeTheme.makeMutedText(this, false, "${starNodes.size} 颗节点 · 已镌刻落印 $engravedCount 颗（点开缩放星域）", 11.5f))
        starHead.addView(shTxt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        starHead.addView(ClaudeTheme.makeGhostChip(this, false, "全屏展开") { showFullscreenStarMapDialog() })
        starCard.addView(starHead, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val miniStarMap = WanshimingStarMapView(this).apply {
            bind(starNodes) { tapped ->
                Toast.makeText(this@MainActivity, "${tapped.title} · 已过 ${tapped.verifiedCount} 次硬验收", Toast.LENGTH_SHORT).show()
            }
        }
        starCard.addView(miniStarMap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(175)))
        contentCol.addView(starCard)

        // 3. Entity Porcelain Month Calendar Grid (recent 14 days with matching weekday header & dot tiles)
        val calCard = ClaudeTheme.makePorcelainCard(this)
        calCard.addView(ClaudeTheme.makeSectionTitle(this, false, "近 14 日实体瓷砖日历（点按切换当天票据）"))
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
        val dayFmt = SimpleDateFormat("dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
        val weekdayCal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        val wkLabels = arrayOf("", "日", "一", "二", "三", "四", "五", "六")
        val nowMs = System.currentTimeMillis()
        val wkHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        for (cIdx in 0..6) {
            val offset = 13 - cIdx
            weekdayCal.timeInMillis = nowMs - offset * 86_400_000L
            val wkChar = wkLabels.getOrElse(weekdayCal.get(Calendar.DAY_OF_WEEK)) { "" }
            wkHeader.addView(
                TextView(this).apply {
                    text = wkChar
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(ClaudeTheme.inkMuted(false))
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (cIdx < 6) marginEnd = dp(4)
                },
            )
        }
        calCard.addView(wkHeader)
        for (rowIdx in 0..1) {
            val calRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (cIdx in 0..6) {
                val offset = 13 - (rowIdx * 7 + cIdx)
                val ts = nowMs - offset * 86_400_000L
                val key = fmt.format(Date(ts))
                val labelDay = dayFmt.format(Date(ts))
                val hasEntries = db.listLifeLedgerByPrefix(key, limit = 1).isNotEmpty()
                val sel = key == selectedCalDayKey
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(4), dp(7), dp(4), dp(7))
                    background = if (sel) {
                        GradientDrawable(
                            GradientDrawable.Orientation.TL_BR,
                            intArrayOf(Color.parseColor("#34579B"), Color.parseColor("#4A6FB5")),
                        ).apply {
                            cornerRadius = dp(11).toFloat()
                        }
                    } else {
                        GradientDrawable().apply {
                            cornerRadius = dp(11).toFloat()
                            setColor(if (hasEntries) Color.parseColor(PorcelainTokens.SIGNAL_SAGE_SOFT) else Color.parseColor("#F4F5F8"))
                            if (hasEntries) setStroke(dp(1), Color.argb(46, 46, 125, 91))
                        }
                    }
                    setOnClickListener {
                        selectedCalDayKey = key
                        archiveGranularity = GRAN_DAY
                        renderAll()
                    }
                }
                tile.addView(
                    TextView(this).apply {
                        text = labelDay
                        gravity = Gravity.CENTER
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = ClaudeTheme.monoBoldTypeface()
                        setTextColor(if (sel) Color.WHITE else if (hasEntries) ClaudeTheme.signalAccent() else ClaudeTheme.inkBody(false))
                    },
                )
                tile.addView(
                    View(this).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(
                                when {
                                    sel -> Color.WHITE
                                    hasEntries -> ClaudeTheme.signalAccent()
                                    else -> Color.argb(40, 24, 28, 38)
                                },
                            )
                        }
                    },
                    LinearLayout.LayoutParams(dp(4), dp(4)).apply { topMargin = dp(4) },
                )
                calRow.addView(
                    tile,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (cIdx < 6) marginEnd = dp(4)
                        bottomMargin = dp(5)
                    },
                )
            }
            calCard.addView(calRow)
        }
        contentCol.addView(calCard)

        // 4. Obsidian Export & Timeline Entries
        val obsCard = ClaudeTheme.makePorcelainCard(this)
        val obsHeadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }
        obsHeadRow.addView(
            TextView(this).apply {
                text = "Obsidian 双写归档与外脑加工"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(ClaudeTheme.inkPrimary(false))
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        obsHeadRow.addView(ClaudeTheme.makeGhostChip(this, false, "预览 .md") { showMarkdownPreviewDialog(prefix) })
        obsCard.addView(obsHeadRow)
        obsCard.addView(ClaudeTheme.makeMutedText(this, false, "状态：${YumaoPrefs.lastObsidianAutoWriteStatus(this)}", 11.5f).apply { setPadding(0, 0, 0, dp(8)) })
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

    // ==================== TAB 3: 防线 (宪法 · 三类名单 · 规则开关) ====================

    private fun renderShieldTab(dp: (Int) -> Int) {
        val a11yReady = AnchorA11yService.isEnabledInSettings(this)
        val overlayReady = RefreezeAlarmReceiver.canDrawOverlays(this)
        val (shizukuReady, shizukuCode) = EntertainmentFreezeController.isShizukuReady()
        val usageReady = UsageStatsCollector.hasUsageStatsAccess(this)
        val notifReady = AnchorLiveNotifListener.isPermissionGranted(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batIgnored = pm?.isIgnoringBatteryOptimizations(packageName) == true

        // 1. Layer 0 Constitutional Guarantee Card
        val constCard = ClaudeTheme.makePorcelainCard(this)
        constCard.addView(
            ClaudeTheme.makePillBadge(this, false, "第 0 层宪法 · 最高优先级永不锁死", ClaudeTheme.signalAccent()),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        constCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                false,
                "系统桌面、图库、文件管理、电话、短信、设置、微信、支付宝、VPN/Tailscale、Gemini 与语锚自身享有硬件级无条件免锁；并内置 3 秒 5 连拦防死循环自动退避 60s 熔断器。",
                13f,
            ),
        )
        contentCol.addView(constCard)

        // 1.5 Real-Time Watchdog & Tier-2 Unfreeze Calibration Card
        val diagCard = ClaudeTheme.makePorcelainCard(this, tintedMist = true)
        diagCard.addView(ClaudeTheme.makeSectionTitle(this, false, "防线实时运行自检与二类刚需校准"))
        val t3Count = YumaoPrefs.blacklistPackages(this).size
        val frontPkgNow = AnchorA11yService.latestFrontPackage.orEmpty().ifBlank { "等待采样" }
        val diagTv = ClaudeTheme.makeMutedText(
            this,
            false,
            "2s巡检:${if (AnchorA11yService.watchdogAlive) "在线" else "未就绪"}  |  三类冻结池:${t3Count}款  |  最近前台:$frontPkgNow",
            11.5f,
        ).apply {
            setTextColor(ClaudeTheme.inkBody(false))
            setPadding(0, 0, 0, dp(10))
        }
        shieldWatchdogTvRef = diagTv
        diagCard.addView(diagTv)
        diagCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "一键校准防线并解冻一/二类应用（仅锁红区）").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    EntertainmentFreezeController.unsuspendTier2AndStudyIfNeeded(this@MainActivity) { _, m ->
                        EntertainmentFreezeController.freezeBlacklist(this@MainActivity, "calibrate")
                        main.post {
                            Toast.makeText(this@MainActivity, m, Toast.LENGTH_LONG).show()
                            renderAll()
                        }
                    }
                }
            },
        )
        contentCol.addView(diagCard)

        // 2. Permissions Diagnostic Card
        val permCard = ClaudeTheme.makePorcelainCard(this)
        permCard.addView(ClaudeTheme.makeSectionTitle(this, false, "双层权限健康诊断"))
        listOf(
            Triple("无障碍守卫 & 随行视界识别", if (a11yReady) "已运行" else "未开（点此直达设置）", a11yReady) to {
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                Unit
            },
            Triple("顶层悬浮窗（零频闪玻璃单槽）", if (overlayReady) "已授权" else "未授权（点此开启）", overlayReady) to {
                RefreezeAlarmReceiver.openOverlaySettings(this)
            },
            Triple("通知读取（增强 Live 语音识别）", if (notifReady) "已开启" else "未开启（点此开启）", notifReady) to {
                runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                Unit
            },
            Triple("Shizuku 静态冻结 + 硬件 appops", if (shizukuReady) "在线" else "离线 ($shizukuCode)", shizukuReady) to {
                EntertainmentFreezeController.openShizukuApp(this)
                Unit
            },
            Triple("使用情况统计 + 电池白名单", "用时:${if (usageReady) "开" else "关"}  白名单:${if (batIgnored) "开" else "关"}", usageReady && batIgnored) to {
                if (!usageReady) runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                else runCatching { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
                Unit
            },
        ).forEachIndexed { idx, (triple, action) ->
            if (idx > 0) permCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
            permCard.addView(
                ClaudeTheme.makeIndexedRowItem(this, false, if (triple.third) "OK" else "!", triple.first, triple.second) { action() },
            )
        }
        contentCol.addView(permCard)

        // 3. Three-Tier App Classification & WorkProfile Card
        val tierCard = ClaudeTheme.makePorcelainCard(this)
        tierCard.addView(ClaudeTheme.makeSectionTitle(this, false, "双层白名单与三类应用管理"))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "1", "一类 · 普适学习工作白名单 (${YumaoPrefs.studyToolPackages(this).size} 个)", "平时防御锁放行；开具体切片局时收窄至当前工作台") {
                showTierMultiPicker("一类 · 学习工作白名单", YumaoPrefs.studyToolPackages(this)) {
                    YumaoPrefs.setStudyToolPackages(this, it)
                    EntertainmentFreezeController.unsuspendSpecificPackages(this, it, "tier1_promote")
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "2", "二类 · 生活刚需限时类 (${YumaoPrefs.lifeUtilityPackages(this).size} 个)", "闲鱼/美团/淘宝/地图等 · 弹 3/5m 票据，到点强制盖屏收回") {
                showTierMultiPicker("二类 · 生活刚需限时类", YumaoPrefs.lifeUtilityPackages(this)) {
                    YumaoPrefs.setLifeUtilityPackages(this, it)
                    EntertainmentFreezeController.unsuspendSpecificPackages(this, it, "tier2_promote")
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "3", "三类 · 纯娱乐红区 (${YumaoPrefs.blacklistPackages(this).size} 个)", "双层冻结拦截 · 须用 10m 验收或奖励卡存款换取限时放行") {
                showTierMultiPicker("三类 · 纯娱乐红区", YumaoPrefs.blacklistPackages(this), excludeConstitutional = true) {
                    YumaoPrefs.setBlacklistPackages(this, it)
                    EntertainmentFreezeController.freezeBlacklist(this, "tier_edit")
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, false))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, false, "0", "追加第 0 层宪法自选保命名单 (${YumaoPrefs.extraSafePackages(this).size} 个)", "除系统级豁免外，额外永不锁定应用") {
                showTierMultiPicker("追加第 0 层宪法保命应用", YumaoPrefs.extraSafePackages(this)) {
                    YumaoPrefs.setExtraSafePackages(this, it); renderAll()
                }
            },
        )
        contentCol.addView(tierCard)

        // 4. Core Guard Rules Switches + Recovery
        val ruleCard = ClaudeTheme.makePorcelainCard(this)
        ruleCard.addView(ClaudeTheme.makeSectionTitle(this, false, "核心守护规则开关"))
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
        addSwitch("开启无障碍三类前台单仲裁拦截", "防频闪底层守卫总开关", YumaoPrefs.a11yGuardEnabled(this)) {
            YumaoPrefs.setA11yGuardEnabled(this, it)
        }
        addSwitch("伴航模式离开 8s 自动抓回纠偏", "在伴航态退出 Gemini 超 8 秒即弹雷达抓回浮层", YumaoPrefs.catchBack8sEnabled(this)) {
            YumaoPrefs.setCatchBack8sEnabled(this, it)
        }
        addSwitch("连续撞锁 3 次触发 3m 静默翻转", "防反复试探：强制冷静 3 分钟（保留 15s 应急审计长按）", YumaoPrefs.silentFlip3mEnabled(this)) {
            YumaoPrefs.setSilentFlip3mEnabled(this, it)
        }
        addSwitch("显示边缘随行玻璃胶囊", "右侧悬浮球：1 键切伴航模式 / 抽奖励卡 / 扔碎片", YumaoPrefs.floatingCapsuleEnabled(this)) {
            YumaoPrefs.setFloatingCapsuleEnabled(this, it)
            if (it) WindowOverlayGuard.showOrUpdateCapsule(this) else WindowOverlayGuard.dismissCapsule()
        }
        addSwitch("彻底静音防乱播 TTS", "推荐保持开启：平时绝不乱念经，仅静音防断心跳除外", !YumaoPrefs.voiceBroadcastEnabled(this)) { quiet ->
            YumaoPrefs.setVoiceBroadcastEnabled(this, !quiet)
        }

        val recRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        recRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "刷 18 题离线库").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setOnClickListener { startActivity(Intent(this@MainActivity, QuizGateActivity::class.java)) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
        )
        recRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "Tailscale & 战役总库").apply {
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

    // ==================== Global Command Drawer, Slices, StarMap & Helpers ====================

    private fun showGlobalCommandDrawer() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "语锚调度中枢", "选择高频动作或切换瓷感护眼混音") { col, dialog ->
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
                makeCmdTile(R.drawable.ic_v10_fragment, ClaudeTheme.vermilion(), "抽奖励卡 (+4m)", "补切片/收情报/转Gemini") {
                    WindowOverlayGuard.showRewardWheelOverlay(this)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
            )
            row1.addView(
                makeCmdTile(R.drawable.ic_v10_slice, ClaudeTheme.sapphire(), "一刀切 10m", "新建并拆成10m积木") {
                    showSliceEditorDialog(null)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            col.addView(row1)

            val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row2.addView(
                makeCmdTile(R.drawable.ic_v10_starmap, Color.parseColor(PorcelainTokens.GOLD_ENGRAVED), "万世铭星图", "全屏缩放点亮星域节点") {
                    showFullscreenStarMapDialog()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
            )
            row2.addView(
                makeCmdTile(R.drawable.ic_v10_now, ClaudeTheme.signalAccent(), "瓷感护眼 3 档", "冷瓷/浅宣暖/薄雾青") {
                    ClaudeTheme.showEyeThemeSheet(this)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            col.addView(row2)

            col.addView(ClaudeTheme.makeHairlineDivider(this, false))
            col.addView(ClaudeTheme.makeIndexedRowItem(this, false, "05", "打开深度工具总库 (Tailscale / API / 战役)", "保留全套低频高阶设定") {
                dialog.dismiss()
                startActivity(Intent(this, ToolHubActivity::class.java))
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
        val label = slice?.title ?: "10m 专项推进"
        val mins = (slice?.durationMin ?: 10).coerceIn(10, 45)
        YumaoPrefs.setActiveWorkProfile(this, prof)
        YumaoPrefs.setActiveFocusSliceId(this, slice?.id.orEmpty())
        YumaoPrefs.setActiveFocusSliceStarNodeId(this, slice?.linkedStarNodeId.orEmpty())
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
                val mins = minOf(10, bal)
                YumaoPrefs.addBreakBankMinutes(this, -mins)
                EntertainmentFreezeController.grantTimedPassForApp(this, pkg, label, mins, "entertainment", "存款放风")
                Toast.makeText(this, "已放行「$label」${mins}分钟", Toast.LENGTH_LONG).show()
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
    }
}
