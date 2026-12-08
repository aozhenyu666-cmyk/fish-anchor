package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveQuotaMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OrchestrationContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskOrchestratorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * V9 Clean 3-Tab Cockpit (`此刻` | `档案` | `防线`):
 * - Zero cluttered home widgets, zero unsolicited TTS chatter, zero small-model toy chatbox.
 * - Tab 1 (`此刻`): Dual-layer lock posture, 10m verification & deposit, open Gemini proactive Q&A, start focus & Live.
 * - Tab 2 (`档案`): Day / Month / Year long-term execution collector, 3-tier app usage bars, auto Obsidian sync, fragment packager.
 * - Tab 3 (`防线`): Dual-layer health (Accessibility + Overlay + Shizuku + Usage + Notif), 3-tier app pickers, read-only constitutional guard, advanced links.
 */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var currentTab = TAB_NOW
    private var archivePeriod = PERIOD_DAY
    private var archiveCategoryFilter: LedgerCategory? = null
    private var appliedThemeSig = ""

    private lateinit var statusHeaderBadge: TextView
    private lateinit var contentCol: LinearLayout
    private val navTabs = ArrayList<Pair<Int, TextView>>()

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

        // 1. Minimal Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(14), dp(10))
        }
        topBar.addView(
            ClaudeTheme.makeDisplayTitle(this, dark, "语锚", 19f),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        statusHeaderBadge = ClaudeTheme.makePillBadge(this, dark, "状态检测中", ClaudeTheme.signalAccent())
        topBar.addView(statusHeaderBadge, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        topBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topBar.addView(
            ClaudeTheme.makeGhostChip(this, dark, "护眼") {
                ClaudeTheme.showEyeThemeSheet(this)
            },
        )
        root.addView(topBar)
        root.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        // 2. Scrollable Tab Body
        contentCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(24))
        }
        root.addView(
            ScrollView(this).apply {
                isFillViewport = true
                addView(contentCol)
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f),
        )

        // 3. Fixed 3-Tab Bottom Bar
        root.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(ClaudeTheme.cardColor(dark))
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }
        listOf(
            TAB_NOW to "⚡ 此刻",
            TAB_ARCHIVE to "🗂 档案",
            TAB_SHIELD to "🛡️ 防线",
        ).forEach { (tabId, label) ->
            val btn = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setPadding(dp(8), dp(9), dp(8), dp(9))
                setOnClickListener {
                    currentTab = tabId
                    renderAll()
                }
            }
            navTabs.add(tabId to btn)
            navBar.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(navBar)

        setContentView(root)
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
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        super.onPause()
    }

    private fun renderAll() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val lockDec = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        val liveOn = AnchorA11yService.latestLiveOnline || AnchorLiveNotifListener.liveNotificationActive
        statusHeaderBadge.text = if (liveOn) "● Live在线 · ${lockDec.statusBadge}" else lockDec.statusBadge
        statusHeaderBadge.setTextColor(if (liveOn || !lockDec.shouldKeepLocked) ClaudeTheme.okGreen() else ClaudeTheme.warnAmber())

        navTabs.forEach { (id, tv) ->
            val selected = id == currentTab
            tv.setTextColor(if (selected) ClaudeTheme.signalAccent() else ClaudeTheme.inkMuted(dark))
            tv.background = if (selected) {
                ClaudeTheme.buttonBackground(this, ClaudeTheme.softPillColor(dark), ClaudeTheme.rippleTintColor(dark), radiusDp = 12)
            } else null
        }

        contentCol.removeAllViews()
        when (currentTab) {
            TAB_NOW -> renderNowTab(dark, dp)
            TAB_ARCHIVE -> renderArchiveTab(dark, dp)
            else -> renderShieldTab(dark, dp)
        }
    }

    // ==================== TAB 1: 此刻 ====================

    private fun renderNowTab(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val now = System.currentTimeMillis()
        val lockDec = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this)
        val bankMin = YumaoPrefs.breakBankBalanceMin(this)
        val liveSec = YumaoPrefs.todayLiveOnlineSec(this)
        val textQuota = LiveCompanionEngine.computeTextQuota(liveSec, YumaoPrefs.todayGeminiTextUsedSec(this))
        val microEnd = YumaoPrefs.microBlockEndWallMs(this)
        val passUntil = YumaoPrefs.tempUnfreezeUntilWallMs(this)

        // 1. Live Timer / Pass Alert if active
        if (microEnd > now) {
            val remMin = ((microEnd - now) / 60_000L + 1).toInt()
            val c = ClaudeTheme.makeCard(this, dark)
            c.addView(ClaudeTheme.makePillBadge(this, dark, "⏱ 专注推进中 · 剩 ${remMin}m · ${YumaoPrefs.microBlockLabel(this)}", ClaudeTheme.signalAccent()))
            c.addView(
                ClaudeTheme.makeStoneButton(this, dark, "进入全屏专注倒计时").apply {
                    setOnClickListener { startActivity(Intent(this@MainActivity, FocusLockActivity::class.java)) }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) },
            )
            contentCol.addView(c)
        } else if (passUntil > now) {
            val remSec = ((passUntil - now) / 1000L).coerceAtLeast(1L)
            val c = ClaudeTheme.makeCard(this, dark)
            c.addView(ClaudeTheme.makePillBadge(this, dark, "🔑 单App放行中：${YumaoPrefs.activeBreakLabel(this)}（剩 ${remSec / 60}分${remSec % 60}秒）", ClaudeTheme.warnAmber()))
            c.addView(
                ClaudeTheme.makeStoneButton(this, dark, "提前收兵并恢复锁机").apply {
                    setOnClickListener {
                        YumaoPrefs.setTempUnfreezeUntilWallMs(this@MainActivity, 0L)
                        YumaoPrefs.clearActiveBreakDeclaration(this@MainActivity)
                        RefreezeAlarmReceiver.cancelRefreezeAlarm(this@MainActivity)
                        EntertainmentFreezeController.freezeBlacklist(this@MainActivity, "manual_early_stop")
                        renderAll()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) },
            )
            contentCol.addView(c)
        }

        // 2. Open Gemini Proactive Question Card (if any)
        val openQs = db.listOpenProactiveQuestions(3)
        if (openQs.isNotEmpty()) {
            val q = openQs.first()
            val qCard = ClaudeTheme.makeCard(this, dark)
            qCard.addView(ClaudeTheme.makePillBadge(this, dark, "❓ 外脑昨日追问 · 待回答 (${openQs.size})", ClaudeTheme.warnAmber()))
            qCard.addView(
                ClaudeTheme.makeBodyText(this, dark, q.questionText, 14.5f).apply {
                    setPadding(0, dp(8), 0, dp(8))
                },
            )
            val ansEt = ClaudeTheme.makeEditText(this, dark, "1句话写清答案，自动写入长期档案…").apply { minLines = 2 }
            qCard.addView(ansEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            qCard.addView(
                ClaudeTheme.makeTerracottaButton(this, "提交作答并归档").apply {
                    setOnClickListener {
                        val ans = ansEt.text.toString().trim()
                        if (ans.length < 3) {
                            Toast.makeText(this@MainActivity, "请写一点实质结论再提交", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        db.answerProactiveQuestion(q.id, ans, q.questionText)
                        LifeLedgerExporter.autoExportTodayAsync(this@MainActivity)
                        Toast.makeText(this@MainActivity, "已写入长期档案", Toast.LENGTH_SHORT).show()
                        renderAll()
                    }
                },
            )
            contentCol.addView(qCard)
        }

        // 3. Today Dashboard Card
        val dashCard = ClaudeTheme.makeCard(this, dark)
        dashCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "今日硬账本"))
        dashCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "**防线状态**：${lockDec.reason}\n" +
                    "**10m硬验收**：${lockDec.currentUnits} / ${lockDec.targetUnits} 格（共 ${lockDec.currentUnits * 10}m） · **娱乐存款**：${bankMin}m\n" +
                    "**Gemini Live**：今日伴航 ${liveSec / 60}m · 文字 2:1 余额 ${textQuota.remainingTextSec / 60}m",
                13.5f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )
        val actRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actRow1.addView(
            ClaudeTheme.makeTerracottaButton(this, "📸 10m 硬验收 (+4m)").apply {
                setOnClickListener { startActivity(Intent(this@MainActivity, VerificationSubmitActivity::class.java)) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(8) },
        )
        actRow1.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🎙 连 Gemini Live").apply {
                setOnClickListener {
                    val (_, msg) = GeminiLiveProbe.launchGeminiApp(this@MainActivity, copyBriefFirst = true)
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        dashCard.addView(actRow1)
        contentCol.addView(dashCard)

        // 4. Current Focus Orchestration Card
        val plan = buildOrchestrationPlan()
        val taskCard = ClaudeTheme.makeCard(this, dark)
        taskCard.addView(ClaudeTheme.makeEyebrow(this, dark, "${plan.activeSlot.label} · 自动排定此刻动手点"))
        taskCard.addView(
            ClaudeTheme.makeDisplayTitle(this, dark, plan.primaryTask.title, 18f).apply {
                setPadding(0, 0, 0, dp(4))
            },
        )
        taskCard.addView(
            ClaudeTheme.makeMutedText(this, dark, "起手动作：${plan.primaryTask.firstStep}", 13f).apply {
                setPadding(0, 0, 0, dp(12))
            },
        )
        val focusRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        focusRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "▶ 开 10m 专注").apply {
                setOnClickListener { startFocusSession(10, plan.primaryTask.title) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        focusRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "开 30m 连续局").apply {
                setOnClickListener { startFocusSession(30, plan.primaryTask.title) }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        taskCard.addView(focusRow)
        contentCol.addView(taskCard)

        // 5. Low-Friction Capture & Withdrawal Card
        val quickCard = ClaudeTheme.makeCard(this, dark)
        quickCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "低摩擦收录与放风支取"))
        quickCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, dark, "01", "3 秒扔 1 句碎片（带分类标签）", "直接写入长期收集器与 Obsidian，无需整理") {
                showQuickFragmentDialog()
            },
        )
        quickCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        quickCard.addView(
            ClaudeTheme.makeIndexedRowItem(this, dark, "02", "粘贴核销 Gemini 回复 / 导出追问", "走单向防忽悠防火墙，自动抽出【主动提问】与明日计划") {
                showPasteGeminiDialog()
            },
        )
        quickCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        quickCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "03",
                "支取娱乐存款（当前余 ${bankMin}m）",
                if (bankMin >= BreakBankPolicy.MIN_WITHDRAW_MIN) "单 App 限时放行，到点悬浮窗强力收回" else "需攒满 5m 硬验收存款方可支取",
            ) {
                showEntertainmentWithdrawDialog()
            },
        )
        contentCol.addView(quickCard)
    }

    // ==================== TAB 2: 档案 (月/年收集器) ====================

    private fun renderArchiveTab(dark: Boolean, dp: (Int) -> Int) {
        val db = YumaoDb.get(this)
        val today = YumaoDb.todayKey()
        val prefix = when (archivePeriod) {
            PERIOD_MONTH -> today.take(7)
            PERIOD_YEAR -> today.take(4)
            else -> today
        }
        val periodLabel = when (archivePeriod) {
            PERIOD_MONTH -> "本月 ($prefix)"
            PERIOD_YEAR -> "全年 ($prefix)"
            else -> "今日 ($prefix)"
        }

        // 1. Period Switcher
        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(PERIOD_DAY to "今日", PERIOD_MONTH to "本月", PERIOD_YEAR to "全年").forEachIndexed { idx, (pCode, label) ->
            val selected = archivePeriod == pCode
            pRow.addView(
                TextView(this).apply {
                    text = label
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(if (selected) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    background = ClaudeTheme.buttonBackground(
                        this@MainActivity,
                        if (selected) ClaudeTheme.signalAccent() else ClaudeTheme.cardColor(dark),
                        ClaudeTheme.rippleTintColor(dark),
                        ClaudeTheme.hairlineColor(dark),
                        radiusDp = 12,
                    )
                    setOnClickListener {
                        archivePeriod = pCode
                        renderAll()
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(8)
                },
            )
        }
        contentCol.addView(pRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Category filter pills
        val catScroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val catChoices: List<LedgerCategory?> = listOf(null) + LedgerCategory.entries
        catChoices.forEach { cat ->
            val selected = archiveCategoryFilter == cat
            catRow.addView(
                TextView(this).apply {
                    text = cat?.label ?: "全部"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setTextColor(if (selected) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
                    setPadding(dp(11), dp(5), dp(11), dp(5))
                    background = ClaudeTheme.buttonBackground(
                        this@MainActivity,
                        if (selected) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(dark),
                        ClaudeTheme.rippleTintColor(dark),
                        radiusDp = 999,
                    )
                    setOnClickListener {
                        archiveCategoryFilter = cat
                        renderAll()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                },
            )
        }
        catScroll.addView(catRow)
        contentCol.addView(catScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // 2. Period Stats + 3-Tier Usage Card
        val summary = db.summarizeLedgerPeriod(prefix)
        val statCard = ClaudeTheme.makeCard(this, dark)
        statCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "$periodLabel 长期资产汇总"))
        val hoursStr = String.format(Locale.US, "%.1fh", summary.totalFocusMin / 60.0)
        statCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "**活跃天数**：${summary.activeDays} 天 · **硬验收**：${summary.totalVerifyUnits} 格（${hoursStr}）\n" +
                    "**碎片沉淀**：${summary.totalFragments} 条 · **外脑追问作答**：${summary.totalQuestionAnswers} 条\n" +
                    "**Live 伴航（今日）**：${YumaoPrefs.todayLiveOnlineSec(this) / 60} 分钟",
                13.5f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )

        val daysBack = when (archivePeriod) {
            PERIOD_MONTH -> 30
            PERIOD_YEAR -> 90
            else -> 1
        }
        val usageDays = db.summarizeDays(daysBack)
        val studyPkgs = YumaoPrefs.studyToolPackages(this).toSet()
        val utilPkgs = YumaoPrefs.lifeUtilityPackages(this).toSet()
        val entPkgs = YumaoPrefs.blacklistPackages(this).toSet()
        var studyM = 0
        var utilM = 0
        var entM = 0
        usageDays.forEach { d ->
            if (d.topApps.isNotEmpty()) {
                studyM += d.topApps.filter { it.pkg in studyPkgs }.sumOf { it.foregroundMin }
                utilM += d.topApps.filter { it.pkg in utilPkgs }.sumOf { it.foregroundMin }
                entM += d.topApps.filter { it.pkg in entPkgs }.sumOf { it.foregroundMin }
            } else {
                studyM += d.studyMin
                entM += d.entertainmentMin
            }
        }
        statCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "三类真实用时：🟢 学习工作 ${studyM}m ｜ 🟡 生活刚需 ${utilM}m ｜ 🔴 纯娱乐 ${entM}m",
                12f,
            ),
        )
        contentCol.addView(statCard)

        // 3. Obsidian Auto-Export & Gemini Packager Card
        val syncCard = ClaudeTheme.makeCard(this, dark)
        syncCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Obsidian 自动落盘与外脑加工"))
        val boundUri = YumaoPrefs.obsidianSafTreeUri(this)
        syncCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "本机目录：${if (boundUri.isBlank()) "未绑定（推荐选手机 Obsidian 根目录）" else "已绑定持久化目录"}\n最近状态：${YumaoPrefs.lastObsidianAutoWriteStatus(this)}",
                12f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )
        val sRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📂 绑定手机目录").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    }
                    runCatching { startActivityForResult(intent, REQ_PICK_OBSIDIAN_TREE) }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        sRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🔄 立即双通道导出").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    LifeLedgerExporter.autoExportTodayAsync(this@MainActivity, forceSyncPc = true) { status ->
                        main.post {
                            Toast.makeText(this@MainActivity, status, Toast.LENGTH_LONG).show()
                            renderAll()
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        syncCard.addView(sRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        syncCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "🤖 打包未加工碎片喂 Gemini（含自动出题指令）").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setOnClickListener {
                    val unprocessed = db.listUnprocessedLedgerEntries(25)
                    val prompt = LifeLedgerModels.buildGeminiDigestPrompt(periodLabel, unprocessed, summary)
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("语锚碎片加工包", prompt))
                    db.markLedgerEntriesProcessed(unprocessed.map { it.id })
                    GeminiLiveProbe.launchGeminiApp(this@MainActivity, copyBriefFirst = false)
                    Toast.makeText(this@MainActivity, "已复制 ${unprocessed.size} 条碎片与出题指令，直接粘贴给 Gemini 即可！", Toast.LENGTH_LONG).show()
                }
            },
        )
        contentCol.addView(syncCard)

        // 4. Structured Timeline List
        val entries = db.listLifeLedgerByPrefix(prefix, categoryFilter = archiveCategoryFilter, limit = 100)
        val listCard = ClaudeTheme.makeCard(this, dark)
        listCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "时间轴流水 (${entries.size} 条)"))
        if (entries.isEmpty()) {
            listCard.addView(ClaudeTheme.makeMutedText(this, dark, "该时段与分类下暂无记录，去做一格 10m 硬验收或扔一条碎片吧。", 13f))
        } else {
            val timeFmt = SimpleDateFormat("MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
            entries.forEachIndexed { idx, e ->
                if (idx > 0) listCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
                val picTag = if (e.screenshotUri.isNotBlank()) " · 📷附图" else ""
                val itemCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(2), dp(10), dp(2), dp(10))
                }
                itemCol.addView(
                    ClaudeTheme.makeMutedText(
                        this,
                        dark,
                        "${timeFmt.format(Date(e.createdAt))} · ${e.category.tag} · ${e.entryType.label}$picTag",
                        11.5f,
                    ),
                )
                itemCol.addView(
                    ClaudeTheme.makeBodyText(this, dark, "**${e.title}**", 14f).apply {
                        setPadding(0, dp(3), 0, dp(2))
                    },
                )
                if (e.doneSlot.isNotBlank()) {
                    itemCol.addView(ClaudeTheme.makeMutedText(this, dark, "内容：${e.doneSlot}", 12.5f))
                }
                if (e.thoughtSlot.isNotBlank()) {
                    itemCol.addView(ClaudeTheme.makeMutedText(this, dark, "念头：${e.thoughtSlot}", 12.5f))
                }
                if (e.nextSlot.isNotBlank()) {
                    itemCol.addView(ClaudeTheme.makeMutedText(this, dark, "下步：${e.nextSlot}", 12.5f))
                }
                listCard.addView(itemCol)
            }
        }
        contentCol.addView(listCard)
    }

    // ==================== TAB 3: 防线 (权限与三类App) ====================

    private fun renderShieldTab(dark: Boolean, dp: (Int) -> Int) {
        val a11yReady = AnchorA11yService.isEnabledInSettings(this)
        val overlayReady = RefreezeAlarmReceiver.canDrawOverlays(this)
        val (shizukuReady, shizukuCode) = EntertainmentFreezeController.isShizukuReady()
        val usageReady = UsageStatsCollector.hasUsageStatsAccess(this)
        val notifReady = AnchorLiveNotifListener.isPermissionGranted(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(packageName) == true

        // 1. Dual-Layer Permission Health Card
        val permCard = ClaudeTheme.makeCard(this, dark)
        permCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "双层真锁权限体检（防吞弹窗/防漏锁）"))

        fun addToggleRow(title: String, sub: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(2), dp(8), dp(2), dp(8))
            }
            val txt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            txt.addView(ClaudeTheme.makeBodyText(this, dark, "**$title**", 14f))
            txt.addView(ClaudeTheme.makeMutedText(this, dark, sub, 12f))
            row.addView(txt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val sw = Switch(this).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            }
            row.addView(sw)
            permCard.addView(row)
        }

        permCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                if (a11yReady) "✅" else "⚠️",
                "无障碍前台守卫（第2层秒拦核心）",
                if (a11yReady) "已运行 · 实时区分三类 App 与桌面保护" else "未开启！点此直达无障碍开启「语锚双层守卫」",
            ) {
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            },
        )
        addToggleRow("启用无障碍三类前台拦截", "关闭后仅保留 Shizuku 黑名单冻结", YumaoPrefs.a11yGuardEnabled(this)) {
            YumaoPrefs.setA11yGuardEnabled(this, it)
        }
        permCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        permCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                if (overlayReady) "✅" else "⚠️",
                "顶层悬浮窗权限（绕过 OriginOS 后台吞弹窗）",
                if (overlayReady) "已授权 · 悬浮胶囊/刚需3m条/到点盖屏已生效" else "未授权！点此授权悬浮窗",
            ) {
                RefreezeAlarmReceiver.openOverlaySettings(this)
            },
        )
        addToggleRow("显示边缘悬浮胶囊 + Gemini Live 伴航", "右侧迷你悬浮条：直连 Live / 悬浮记碎片 / 接追问", YumaoPrefs.floatingCapsuleEnabled(this)) {
            YumaoPrefs.setFloatingCapsuleEnabled(this, it)
            if (it) WindowOverlayGuard.showOrUpdateCapsule(this) else WindowOverlayGuard.dismissCapsule()
        }
        permCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        permCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                if (shizukuReady) "✅" else "⚪",
                "Shizuku 底层静态冻结（第1层图标灰显）",
                if (shizukuReady) "在线 · 娱乐应用平时直接系统挂起" else "当前离线 ($shizukuCode)，点此拉起 Shizuku",
            ) {
                if (!EntertainmentFreezeController.openShizukuApp(this)) {
                    Toast.makeText(this, "未检测到 Shizuku App", Toast.LENGTH_SHORT).show()
                }
            },
        )
        permCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                if (usageReady) "✅" else "⚠️",
                "应用使用情况权限（三类用时统计与防作弊）",
                if (usageReady) "已授权" else "未授权！点此开启使用情况访问",
            ) {
                runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            },
        )
        permCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                if (notifReady && batteryIgnored) "✅" else "⚪",
                "电池白名单 & 通知读取（防杀后台 & 加强 Live 识别）",
                "忽略电池优化：${if (batteryIgnored) "已豁免" else "点此豁免"} · 通知读取：${if (notifReady) "已开" else "长按开"}",
            ) {
                if (!batteryIgnored) {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                    }
                } else {
                    runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }
            },
        )
        contentCol.addView(permCard)

        // 2. Three-Tier App Classification Card
        val tierCard = ClaudeTheme.makeCard(this, dark)
        tierCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "三类应用权限与第0层宪法保护"))
        val studyCount = YumaoPrefs.studyToolPackages(this).size
        val utilCount = YumaoPrefs.lifeUtilityPackages(this).size
        val entCount = YumaoPrefs.blacklistPackages(this).size
        val extraCount = YumaoPrefs.extraSafePackages(this).size

        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "🟢",
                "一类 · 学习工作白名单（$studyCount 个）",
                "粉笔/华图/Obsidian/Anki/WPS/网盘等 · 学习段完全放行",
            ) {
                showTierMultiPicker("一类 · 学习工作白名单", YumaoPrefs.studyToolPackages(this)) { picked ->
                    YumaoPrefs.setStudyToolPackages(this, picked)
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "🟡",
                "二类 · 生活刚需限时类（$utilCount 个）",
                "闲鱼/美团/淘宝/地图/浏览器等 · 打开即弹 3m/5m 顶层条",
            ) {
                showTierMultiPicker("二类 · 生活刚需限时类", YumaoPrefs.lifeUtilityPackages(this)) { picked ->
                    YumaoPrefs.setLifeUtilityPackages(this, picked)
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "🔴",
                "三类 · 纯娱乐红区（$entCount 个）",
                "抖音/B站/小红书/游戏等 · 双层严守，需用 10m 存款放行",
            ) {
                showTierMultiPicker("三类 · 纯娱乐红区（受宪法保护屏蔽）", YumaoPrefs.blacklistPackages(this), excludeConstitutional = true) { picked ->
                    YumaoPrefs.setBlacklistPackages(this, picked)
                    EntertainmentFreezeController.freezeBlacklist(this, "tier_edit")
                    renderAll()
                }
            },
        )
        tierCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        tierCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "🛡️",
                "第 0 层 · 宪法永不锁保命区（额外自选 $extraCount 个）",
                "系统桌面(Launcher)/图库/文件管理/电话/相机/微信/支付宝/VPN/Gemini/语锚 硬件级直通放行",
            ) {
                showTierMultiPicker("追加宪法额外保命应用", YumaoPrefs.extraSafePackages(this)) { picked ->
                    YumaoPrefs.setExtraSafePackages(this, picked)
                    renderAll()
                }
            },
        )
        contentCol.addView(tierCard)

        // 3. Calibration, Deep Tools & Recovery Card
        val advCard = ClaudeTheme.makeCard(this, dark)
        advCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Live 坐标标定与深度设置页"))
        val (lx, ly) = YumaoPrefs.liveCalibratedCoords(this)
        advCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "🎯",
                "Gemini Live 按钮坐标标定 (${(lx * 100).toInt()}%, ${(ly * 100).toInt()}%)",
                "若你的手机右下角 Live 图标位置偏移，可在此微调或点击测试手势",
            ) {
                showLiveCalibrateDialog()
            },
        )
        advCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        advCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "🗓",
                "作息时段 · 保底模式与 Gemini 桥接",
                "修改 08-11/14-17 时段、全日/上下午保底模式与 Tailscale PC IP",
            ) {
                startActivity(Intent(this, ToolHubActivity::class.java).apply {
                    putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_BRIDGE)
                })
            },
        )
        advCard.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        advCard.addView(
            ClaudeTheme.makeIndexedRowItem(
                this,
                dark,
                "🧰",
                "打开高级工具总库（战役 / 题库 / 现实死线 / 条例）",
                "保留全部深层设置页面，不占首页空间",
            ) {
                startActivity(Intent(this, ToolHubActivity::class.java))
            },
        )
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        btnRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "立即测试冻结娱乐").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    EntertainmentFreezeController.freezeBlacklist(this@MainActivity, "manual_test") { _, m ->
                        main.post { Toast.makeText(this@MainActivity, m, Toast.LENGTH_LONG).show() }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        btnRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "紧急全解冻恢复").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    EntertainmentFreezeController.unfreezeAllForRecovery(this@MainActivity, "manual_recover") { _, m ->
                        main.post { Toast.makeText(this@MainActivity, m, Toast.LENGTH_LONG).show() }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        advCard.addView(btnRow)
        contentCol.addView(advCard)
    }

    // ==================== Helpers & Dialogs ====================

    private fun buildOrchestrationPlan() = run {
        val now = System.currentTimeMillis()
        val db = YumaoDb.get(this)
        val c = db.activeCampaign()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        TaskOrchestratorEngine.orchestrate(
            OrchestrationContext(
                nowWallMs = now,
                todayKey = YumaoDb.todayKey(now),
                hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                policy = YumaoPrefs.schedulePolicy(this),
                rules = db.rulesMap(),
                energyMode = c.energyMode,
                campaignName = c.name,
                campaignTask3d = c.task3dTitle,
                tomorrowFirstStep = c.tomorrowFirstStep,
                urgentRealTasks = db.listOpenRealTasks(10),
                dueReviews = db.pickDueReviewCandidates(),
                customTasks = db.listCustomTaskSources(onlyEnabled = true),
                staleFragments = db.listStaleUnresolvedFragments(),
                queuedAiPushCount = YumaoPrefs.queuedAiPushes(this).size,
                todayCoreMin = db.summarizeDays(1).firstOrNull()?.coreInvestedMin ?: 0,
                tailscaleOnline = now - YumaoPrefs.lastTailscaleOnlineWallMs(this) < 12 * 3600_000L,
            ),
        )
    }

    private fun startFocusSession(minutes: Int, title: String) {
        EntertainmentFreezeController.freezeBlacklist(this, "focus_start")
        MicroBlockService.startOrResume(this, minutes, title)
        startActivity(
            Intent(this, FocusLockActivity::class.java).apply {
                putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, minutes)
                putExtra(FocusLockActivity.EXTRA_GOAL_LABEL, title)
                putExtra(FocusLockActivity.EXTRA_AUTO_FREEZE, true)
            },
        )
    }

    private fun showQuickFragmentDialog() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        var pickedCat = LedgerCategory.THOUGHT
        ClaudeTheme.makeBottomSheetDialog(this, "3 秒扔 1 句碎片", "选择分类后直接保存进长期档案 + 自动落盘 Obsidian") { col, dialog ->
            val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val pills = ArrayList<Pair<LedgerCategory, TextView>>()
            LedgerCategory.entries.forEach { cat ->
                val tv = TextView(this).apply {
                    text = cat.label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    setOnClickListener {
                        pickedCat = cat
                        pills.forEach { (c, view) ->
                            val active = c == pickedCat
                            view.setTextColor(if (active) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
                            view.background = ClaudeTheme.buttonBackground(this@MainActivity, if (active) ClaudeTheme.signalAccent() else ClaudeTheme.softPillColor(dark), ClaudeTheme.rippleTintColor(dark), radiusDp = 999)
                        }
                    }
                }
                pills.add(cat to tv)
                catRow.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            }
            pills.first { it.first == pickedCat }.second.performClick()
            col.addView(catRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

            val et = ClaudeTheme.makeEditText(this, dark, "写下卡点 / 灵感 / 家里待核实事项…").apply { minLines = 3 }
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "存入长期档案并同步").apply {
                    setOnClickListener {
                        val txt = et.text.toString().trim()
                        if (txt.isNotEmpty()) {
                            YumaoDb.get(this@MainActivity).insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, pickedCat, txt.take(40), doneSlot = txt)
                            YumaoDb.get(this@MainActivity).saveMemory("fragment", txt.take(32), txt)
                            LifeLedgerExporter.autoExportTodayAsync(this@MainActivity)
                            Toast.makeText(this@MainActivity, "已写入[${pickedCat.tag}]档案", Toast.LENGTH_SHORT).show()
                        }
                        dialog.dismiss()
                        renderAll()
                    }
                },
            )
        }.show()
    }

    private fun showPasteGeminiDialog() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val prefill = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty().trim()
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        ClaudeTheme.makeBottomSheetDialog(this, "粘贴核销 Gemini 回复", "经过单向防忽悠防火墙校验，自动吸收【主动提问】与计划") { col, dialog ->
            val et = ClaudeTheme.makeEditText(this, dark, "粘贴 Gemini 回复…").apply {
                minLines = 4
                if (prefill.isNotEmpty()) setText(prefill)
            }
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "校验并执行回流").apply {
                    setOnClickListener {
                        dialog.dismiss()
                        ingestExternalText(et.text.toString())
                    }
                },
            )
        }.show()
    }

    private fun showEntertainmentWithdrawDialog() {
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        if (bal < BreakBankPolicy.MIN_WITHDRAW_MIN) {
            Toast.makeText(this, "放风存款不足 5m（当前 ${bal}m），先完成 1 格 10m 硬验收！", Toast.LENGTH_LONG).show()
            return
        }
        val pkgs = YumaoPrefs.blacklistPackages(this)
        if (pkgs.isEmpty()) {
            Toast.makeText(this, "娱乐黑名单为空", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = pkgs.map { resolveAppLabel(it) to it }
        AlertDialog.Builder(this)
            .setTitle("选择唯一放风娱乐 App（存款余 ${bal}m，到点强制盖屏收回）")
            .setItems(labels.map { it.first }.toTypedArray()) { _, which ->
                val (label, pkg) = labels[which]
                val mins = minOf(10, bal)
                YumaoPrefs.addBreakBankMinutes(this, -mins)
                EntertainmentFreezeController.grantTimedPassForApp(this, pkg, label, mins, "entertainment", "存款单App放风")
                Toast.makeText(this, "已放行「$label」${mins}分钟，到点强制收回", Toast.LENGTH_LONG).show()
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
        val pm = packageManager
        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrNull().orEmpty()
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != packageName }
            .filterNot { excludeConstitutional && AppTierGuardEngine.isConstitutionalPackage(it.packageName, packageName) }
            .map { ai ->
                val lbl = runCatching { pm.getApplicationLabel(ai).toString() }.getOrNull().orEmpty().ifBlank { ai.packageName }
                "$lbl (${ai.packageName})" to ai.packageName
            }
            .sortedBy { it.first.lowercase() }

        val curSet = currentSelection.toMutableSet()
        val displayArr = installed.map { it.first }.toTypedArray()
        val checkedArr = BooleanArray(installed.size) { idx -> installed[idx].second in curSet }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setMultiChoiceItems(displayArr, checkedArr) { _, idx, isChecked ->
                val pkg = installed[idx].second
                if (isChecked) curSet.add(pkg) else curSet.remove(pkg)
            }
            .setPositiveButton("保存") { _, _ ->
                onSaved(curSet.toList())
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showLiveCalibrateDialog() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val (curX, curY) = YumaoPrefs.liveCalibratedCoords(this)
        ClaudeTheme.makeBottomSheetDialog(this, "Gemini Live 图标坐标标定", "用于手势辅助点击（百分比 0.05 ~ 0.96）") { col, dialog ->
            val xEt = ClaudeTheme.makeEditText(this, dark, "X 比例 (默认 0.88)").apply { setText(curX.toString()) }
            val yEt = ClaudeTheme.makeEditText(this, dark, "Y 比例 (默认 0.90)").apply { setText(curY.toString()) }
            col.addView(xEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            col.addView(yEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "保存坐标并测试点击").apply {
                    setOnClickListener {
                        val nx = xEt.text.toString().toFloatOrNull() ?: curX
                        val ny = yEt.text.toString().toFloatOrNull() ?: curY
                        YumaoPrefs.setLiveCalibratedCoords(this@MainActivity, nx, ny)
                        dialog.dismiss()
                        AnchorA11yService.instance?.performTap(nx, ny)
                        Toast.makeText(this@MainActivity, "已保存坐标 ($nx, $ny)", Toast.LENGTH_SHORT).show()
                        renderAll()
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
        ingestExternalText(raw)
    }

    private fun ingestExternalText(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        val db = YumaoDb.get(this)

        val questions = LifeLedgerModels.parseProactiveQuestionsFromText(clean)
        questions.forEach { db.addProactiveQuestion(it, "gemini_share") }

        val parsed = GeminiBridgeParser.parseSharedText(clean)
        val guard = HardVerificationEngine.guardExternalDirective(parsed.directive, clean)
        if (!guard.allowed) {
            Toast.makeText(this, guard.reason, Toast.LENGTH_LONG).show()
            renderAll()
            return
        }

        val logs = ArrayList<String>()
        if (questions.isNotEmpty()) logs.add("已收入 ${questions.size} 个明日主动追问")
        parsed.directive?.let { dir ->
            val (_, msg, _) = YumaoApiAgent.executeDirective(this, dir)
            logs.add(msg)
        }
        parsed.schedulePatch?.let { patch ->
            val next = patch.applyTo(YumaoPrefs.schedulePolicy(this))
            YumaoPrefs.saveSchedulePolicy(this, next)
            logs.add("已更新作息设定")
        }
        parsed.customTasks.forEach { db.upsertCustomTaskSource(it) }
        if (parsed.customTasks.isNotEmpty()) logs.add("导入 ${parsed.customTasks.size} 个固定任务")
        parsed.extractedRealTasks.forEach { db.addRealWorldTask(it) }
        if (parsed.extractedRealTasks.isNotEmpty()) logs.add("抽出 ${parsed.extractedRealTasks.size} 条现实待办")
        if (parsed.queuedPushes.isNotEmpty()) {
            YumaoPrefs.enqueueAiPushes(this, parsed.queuedPushes)
            logs.add("排队 ${parsed.queuedPushes.size} 张弹窗卡片")
        }
        if (logs.isEmpty()) {
            db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.THOUGHT, clean.take(40), doneSlot = clean.take(360))
            db.saveMemory("fragment", clean.take(32), clean)
            logs.add("已存入碎片档案")
        }
        LifeLedgerExporter.autoExportTodayAsync(this)
        Toast.makeText(this, logs.joinToString(" · "), Toast.LENGTH_LONG).show()
        renderAll()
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
                main.post {
                    Toast.makeText(this@MainActivity, status, Toast.LENGTH_LONG).show()
                    renderAll()
                }
            }
        }
    }

    private fun resolveAppLabel(pkg: String): String = runCatching {
        val ai = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(pkg, 0)
        }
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
        private const val PERIOD_DAY = 0
        private const val PERIOD_MONTH = 1
        private const val PERIOD_YEAR = 2
        private const val REQ_PICK_OBSIDIAN_TREE = 9001
    }
}
