package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.Manifest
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
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorGuardianService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    private var anchorExpanded = false
    private lateinit var chatScroll: ScrollView
    private lateinit var chatContainer: LinearLayout
    private lateinit var inputEt: EditText
    private lateinit var sendBtn: Button
    private var inFlight = false
    private var clipDialogShowing = false

    private val timerUiTicker = object : Runnable {
        override fun run() {
            refreshTimerBanner()
            main.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        // 1. Top slim bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(10))
        }
        campaignTitleTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(ClaudeTheme.inkPrimary(dark))
            setOnClickListener {
                startActivity(Intent(this@MainActivity, ToolHubActivity::class.java).apply {
                    putExtra(ToolHubActivity.EXTRA_PAGE, ToolHubActivity.PAGE_CAMPAIGNS)
                })
            }
        }
        header.addView(campaignTitleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        energyPillTv = ClaudeTheme.makePillBadge(this, dark, "正常冲刺", ClaudeTheme.terracotta()).apply {
            isClickable = true
            setOnClickListener { cycleEnergyMode() }
        }
        header.addView(
            energyPillTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            },
        )

        val hubBtn = ClaudeTheme.makeStoneButton(this, dark, "🧰 总库").apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnClickListener {
                startActivity(Intent(this@MainActivity, ToolHubActivity::class.java))
            }
        }
        header.addView(hubBtn)
        root.addView(header)
        root.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        // 2. Conditional slim active countdown bar (wall-clock persisted)
        timerBannerTv = TextView(this).apply {
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(ClaudeTheme.terracotta())
            setBackgroundColor(ClaudeTheme.softPillColor(dark))
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { showTimerActionsDialog() }
        }
        root.addView(timerBannerTv)

        // 2b. Permanent compact visual anchor strip (always visible even when chat history exists)
        anchorSummaryTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = ClaudeTheme.thickBodyTypeface()
            setTextColor(ClaudeTheme.inkBody(dark))
            setBackgroundColor(ClaudeTheme.cardColor(dark))
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener {
                anchorExpanded = !anchorExpanded
                refreshAnchorBar()
            }
        }
        root.addView(anchorSummaryTv)
        root.addView(ClaudeTheme.makeHairlineDivider(this, dark))

        // 3. Spacious clean chat stream
        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
        }
        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            addView(chatContainer)
        }
        root.addView(chatScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // 4. Bottom 3-chip helper strip + composer bar
        root.addView(ClaudeTheme.makeHairlineDivider(this, dark))
        val helperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(8), dp(12), dp(4))
        }
        helperRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🎙️ 进 Gemini/Live").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener {
                    val (_, msg) = YumaoApiAgent.copyExternalBriefAndLaunchGemini(this@MainActivity)
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) },
        )
        helperRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "⏱️ 催命哨").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener { showMicroBlockDialog() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(6) },
        )
        helperRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "📋 导入/碎片").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener { showImportOrFragmentDialog() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f),
        )
        root.addView(helperRow)

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(12))
        }
        inputEt = ClaudeTheme.makeEditText(this, dark, "汇报进度、问今日数据、申批放风或改条例…").apply {
            maxLines = 4
        }
        composer.addView(
            inputEt,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        sendBtn = ClaudeTheme.makeTerracottaButton(this, "发送").apply {
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener { submitComposer() }
        }
        composer.addView(sendBtn)
        root.addView(composer)

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this)
        UsageStatsCollector.refreshAsyncIfStale(this) { main.post { refreshHeader() } }
        refreshHeader()
        refreshTimerBanner()
        refreshChatList()
        main.removeCallbacks(timerUiTicker)
        main.post(timerUiTicker)
        val pendingMs = YumaoPrefs.pendingProactivePopupWallMs(this)
        val now = System.currentTimeMillis()
        if (pendingMs > 0L && (now - pendingMs) in 0L..(3 * 3600_000L) &&
            !ProactiveCardEngine.shouldSuppressPopup(
                nowWallMs = now,
                microBlockEndWallMs = YumaoPrefs.microBlockEndWallMs(this),
                tempBreakEndWallMs = YumaoPrefs.tempUnfreezeUntilWallMs(this),
                screenInteractive = true,
                rules = YumaoDb.get(this).rulesMap(),
            )
        ) {
            YumaoPrefs.setPendingProactivePopupWallMs(this, 0L)
            startActivity(Intent(this, ProactivePopupActivity::class.java))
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
        val (shReady, _) = EntertainmentFreezeController.isShizukuReady()
        val shDot = if (shReady) "" else " · 伴侣模式"
        campaignTitleTv.text = "${c.name} · $dTag (${c.doneUnits}/${c.targetUnits}${c.unitLabel})$shDot"
        energyPillTv.text = c.energyMode.label
        refreshAnchorBar()
    }

    private fun refreshAnchorBar() {
        val db = YumaoDb.get(this)
        val c = db.activeCampaign()
        val now = System.currentTimeMillis()
        val bankMin = YumaoPrefs.breakBankBalanceMin(this)
        val topReal = RealWorldTaskEngine.pickTopUrgentTask(db.listOpenRealTasks(10), now)
        val realAlert = if (topReal != null && topReal.dueWallMs <= now + 48 * 3600_000L) {
            val tag = RealWorldTaskEngine.formatUrgencyTag(topReal, now)
            "\n🚨 现实事[$tag]：${topReal.title.take(18)} · 起手：${topReal.firstStep.take(18)}"
        } else ""
        val task = c.task3dTitle.ifBlank { "先定今日 1 个 15m 起手动作" }
        val step = c.tomorrowFirstStep.ifBlank { "坐桌前翻开第 1 页并启动 15m 催命哨" }
        anchorSummaryTv.text = if (anchorExpanded) {
            "🏦 放风存款：${bankMin}m（仅限单App声明支取）\n📌 3日死任务：$task\n• 72h死线：${c.nearestDeadline.ifBlank { "待补充" }}\n• 起手动作：$step$realAlert（点击收起）"
        } else {
            val shortReal = if (realAlert.isNotEmpty()) "\n🚨 现实事：${topReal!!.title.take(16)} (${RealWorldTaskEngine.formatUrgencyTag(topReal, now)})" else ""
            "🏦 存款${bankMin}m ｜ 📌 ${task.take(16)} ｜ 起手：${step.take(14)}$shortReal"
        }
    }

    private fun refreshTimerBanner() {
        val now = System.currentTimeMillis()
        val microEnd = YumaoPrefs.microBlockEndWallMs(this)
        val breakEnd = YumaoPrefs.tempUnfreezeUntilWallMs(this)
        val parts = ArrayList<String>()
        if (microEnd > now) {
            val sec = ((microEnd - now) / 1000L).toInt()
            val lbl = YumaoPrefs.microBlockLabel(this).ifBlank { "催命哨" }
            val ckInt = YumaoPrefs.sessionCheckpointIntervalMin(this)
            val prefix = if (ckInt > 0) "🎯45m局" else "⏱"
            parts.add("$prefix %02d:%02d $lbl".format(sec / 60, sec % 60))
        }
        if (breakEnd > now) {
            val sec = ((breakEnd - now) / 1000L).toInt()
            val appLbl = YumaoPrefs.activeBreakLabel(this).ifBlank { "单App" }
            val pur = YumaoPrefs.activeBreakPurpose(this).take(10)
            val purStr = if (pur.isNotBlank()) "($pur)" else ""
            parts.add("🔓 %02d:%02d $appLbl$purStr".format(sec / 60, sec % 60))
        }
        if (parts.isEmpty()) {
            timerBannerTv.visibility = View.GONE
        } else {
            timerBannerTv.visibility = View.VISIBLE
            timerBannerTv.text = parts.joinToString("  ｜  ") + "（点击管理）"
        }
    }

    private fun refreshChatList() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val db = YumaoDb.get(this)
        val msgs = db.recentChatMessages(50)
        chatContainer.removeAllViews()

        if (msgs.isEmpty()) {
            val c = db.activeCampaign()
            val welcome = ClaudeTheme.makeCard(this, dark)
            welcome.addView(ClaudeTheme.makePillBadge(this, dark, "当前战役 · ${c.energyMode.label}", ClaudeTheme.terracotta()))
            welcome.addView(
                ClaudeTheme.makeDisplayTitle(this, dark, c.task3dTitle.ifBlank { "先定一个极小的今日 15m 动作" }, 18f)
                    .apply { setPadding(0, dp(8), 0, dp(6)) },
            )
            welcome.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    dark,
                    "• 72h 最近死线：${c.nearestDeadline.ifBlank { "待补充" }}\n• 明早/此刻起点：${c.tomorrowFirstStep.ifBlank { "坐桌前翻开第 1 页并启动 15m 催命哨" }}",
                    13.5f,
                ).apply { setPadding(0, 0, 0, dp(10)) },
            )
            val quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val prompts = listOf("查我今天手机明细", "刚做完一组题交差", "我想放风15分钟")
            prompts.forEachIndexed { idx, p ->
                quickRow.addView(
                    ClaudeTheme.makeStoneButton(this, dark, p).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        setPadding(dp(8), dp(6), dp(8), dp(6))
                        setOnClickListener { sendText(p) }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < prompts.lastIndex) marginEnd = dp(6)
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
            val bubble = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = if (isUser) {
                    ClaudeTheme.softCardDrawable(context, dark, 16)
                } else {
                    ClaudeTheme.cardDrawable(context, dark, 16)
                }
                setPadding(dp(14), dp(11), dp(14), dp(11))
            }
            val meta = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val who = if (isUser) "你" else "语锚参谋"
            val tag = if (m.moodTag.isNotBlank()) " · ${m.moodTag}" else ""
            meta.addView(
                ClaudeTheme.makeMutedText(this, dark, "$who$tag  ${timeFmt.format(Date(m.createdAt))}", 11f),
            )
            bubble.addView(meta)

            if (m.toolBadges.isNotEmpty()) {
                val badgeLine = m.toolBadges.joinToString("  ") { "[$it]" }
                bubble.addView(
                    ClaudeTheme.makeMutedText(this, dark, badgeLine, 11.5f).apply {
                        setTextColor(ClaudeTheme.terracotta())
                        setPadding(0, dp(4), 0, dp(2))
                    },
                )
            }

            bubble.addView(
                ClaudeTheme.makeBodyText(this, dark, m.content, 14f).apply {
                    setPadding(0, dp(4), 0, 0)
                },
            )
            bubble.setOnLongClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("语锚消息", m.content))
                Toast.makeText(this, "已复制本条消息", Toast.LENGTH_SHORT).show()
                true
            }
            chatContainer.addView(
                bubble,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                },
            )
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

        val options = arrayOf(
            "🎯 开 45m 结构化局（每10m打点 · 完工+15m放风存款）",
            "⏱️ 开 ${suggest1}m 催命哨微块（完工+5m放风存款）",
            "🏦 支取放风存款（当前余额 ${bankBal}m · 须申报单App+目的）",
        )
        AlertDialog.Builder(this)
            .setTitle("专注计时与放风银行（切屏不重置）")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showStructuredSession45Dialog(label)
                    1 -> {
                        MicroBlockService.startOrResume(this, suggest1, label)
                        refreshTimerBanner()
                    }
                    2 -> showWithdrawBreakDialog()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showStructuredSession45Dialog(defaultGoal: String) {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        val et = ClaudeTheme.makeEditText(this, dark, "这 45 分钟唯一死守目标（如：盘清资料分析2篇+改简历第1段）").apply {
            setText(defaultGoal)
            minLines = 2
        }
        box.addView(et)
        AlertDialog.Builder(this)
            .setTitle("🎯 开启 45m 结构化专注局（每10m验收）")
            .setMessage("第10/20/30m将响铃弹出15秒短打点防走神，完工自动存入 +15m 放风存款。")
            .setView(box)
            .setPositiveButton("立刻开局") { _, _ ->
                val goal = et.text.toString().trim().ifBlank { defaultGoal }
                MicroBlockService.startOrResume(this, 45, goal, checkpointIntervalMin = 10)
                refreshTimerBanner()
                Toast.makeText(this, "45m专注局已启动，10m后首轮验收", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showWithdrawBreakDialog() {
        val db = YumaoDb.get(this)
        val bal = YumaoPrefs.breakBankBalanceMin(this)
        val rules = db.rulesMap()
        val maxRule = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_MAX_BREAK_MIN, 20).coerceIn(5, 45)
        if (bal < BreakBankPolicy.MIN_WITHDRAW_MIN) {
            AlertDialog.Builder(this)
                .setTitle("🏦 放风存款余额不足 (${bal}m)")
                .setMessage("满 ${BreakBankPolicy.MIN_WITHDRAW_MIN}m 起兑。\n• 完成 1 个 15-20m 微块：+${BreakBankPolicy.REWARD_MICRO_15_20_MIN}m\n• 完成 1 局 45m 结构化专注：+${BreakBankPolicy.REWARD_SESSION_45_MIN}m\n• 通过 1 次随机思考弹窗：+${BreakBankPolicy.REWARD_POPUP_THINK_MIN}m")
                .setPositiveButton("明白了", null)
                .show()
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

        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        var selectedIdx = 0
        val appBtn = ClaudeTheme.makeStoneButton(this, dark, "已选唯一App：${appPairs[0].second}（点击更换）").apply {
            setOnClickListener {
                val labels = appPairs.map { "${it.second} (${it.first})" }.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("选择本次唯一允许解冻的 App")
                    .setSingleChoiceItems(labels, selectedIdx) { d, which ->
                        selectedIdx = which
                        text = "已选唯一App：${appPairs[which].second}（点击更换）"
                        d.dismiss()
                    }
                    .show()
            }
        }
        box.addView(appBtn)

        val purposeEt = ClaudeTheme.makeEditText(this, dark, "写明具体干什么（例：看1集历史纪录片 / 打1局排位，禁写随便刷）").apply {
            minLines = 2
        }
        box.addView(
            purposeEt,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(8); bottomMargin = dp(8) },
        )

        val durOptions = listOf(5, 10, 15, 20).filter { it <= minOf(bal, maxRule) }.ifEmpty { listOf(5) }
        var selectedDur = durOptions.last().coerceAtMost(15)
        val rg = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        durOptions.forEach { mins ->
            val rb = RadioButton(this).apply {
                text = "${mins}m"
                id = View.generateViewId()
                isChecked = (mins == selectedDur)
                setOnClickListener { selectedDur = mins }
            }
            rg.addView(rb)
        }
        box.addView(rg)

        AlertDialog.Builder(this)
            .setTitle("🏦 申报单 App 支取放风（余额 ${bal}m）")
            .setMessage("放风期间禁止中途切换其他娱乐 App，违约将自动扣减 ${BreakBankPolicy.HOP_PENALTY_MIN}m 存款。")
            .setView(box)
            .setPositiveButton("核验并开启单App放风") { _, _ ->
                val (pkg, lbl) = appPairs[selectedIdx]
                val purpose = purposeEt.text.toString().trim()
                val check = BreakBankPolicy.evaluateWithdrawal(bal, selectedDur, maxRule, pkg, purpose)
                if (!check.allowed) {
                    Toast.makeText(this, check.reason, Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                YumaoPrefs.setBreakBankBalanceMin(this, check.remainingBankMin)
                EntertainmentFreezeController.tempUnfreezeSingleAppForMinutes(
                    context = this,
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
                    content = "🔓 已批准单 App 放风 ${check.grantedMin}m：【$lbl】$purpose（存款余 ${check.remainingBankMin}m；禁止切其他娱乐 App）",
                    toolBadges = listOf("🔓 $lbl ${check.grantedMin}m", "🏦 余${check.remainingBankMin}m"),
                    moodTag = "单App放风",
                )
                refreshAnchorBar(); refreshTimerBanner(); refreshChatList()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showTimerActionsDialog() {
        val now = System.currentTimeMillis()
        val microRunning = YumaoPrefs.microBlockEndWallMs(this) > now
        val breakRunning = YumaoPrefs.tempUnfreezeUntilWallMs(this) > now
        val options = ArrayList<String>()
        if (microRunning) options.add("⏹ 提前结束当前催命哨")
        if (breakRunning) options.add("🔒 提前结束放风并立即重新灰显娱乐")
        if (options.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("当前运行中计时")
            .setItems(options.toTypedArray()) { _, which ->
                val choice = options[which]
                if (choice.contains("催命哨")) {
                    MicroBlockService.stop(this)
                    Toast.makeText(this, "已停止催命哨", Toast.LENGTH_SHORT).show()
                } else {
                    YumaoPrefs.setTempUnfreezeUntilWallMs(this, 0L)
                    RefreezeAlarmReceiver.cancelRefreezeAlarm(this)
                    EntertainmentFreezeController.freezeBlacklist(this, "manual_early_refreeze") { _, m ->
                        main.post { Toast.makeText(this@MainActivity, m, Toast.LENGTH_SHORT).show() }
                    }
                }
                refreshTimerBanner()
            }
            .show()
    }

    private fun showImportOrFragmentDialog() {
        val clipText = readClipboardSafely()
        if (clipText.contains("语锚指令")) {
            showImportAndFragmentEditor(clipText)
            return
        }
        val items = arrayOf(
            "📌 3秒记1件现实事（自动识时间/拆2分钟起手）",
            "📥 粘贴核销外部 Gemini【语锚指令】",
            "📝 随手记 1 句普通碎片",
        )
        AlertDialog.Builder(this)
            .setTitle("快速记录与指令导入")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showQuickRealTaskDialog()
                    1 -> showImportAndFragmentEditor(clipText)
                    else -> showImportAndFragmentEditor("")
                }
            }
            .show()
    }

    private fun showQuickRealTaskDialog() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        val edit = ClaudeTheme.makeEditText(this, dark, "一句话输入（例：明天下午3点带爸复诊 / 周五前缴社保）").apply {
            minLines = 2
        }
        box.addView(edit)
        AlertDialog.Builder(this)
            .setTitle("📌 3秒防爆雷录入")
            .setView(box)
            .setPositiveButton("立刻拆出2分钟起手") { _, _ ->
                val raw = edit.text.toString().trim()
                if (raw.isEmpty()) return@setPositiveButton
                val row = YumaoDb.get(this).addRealWorldTask(raw)
                refreshAnchorBar()
                Toast.makeText(this, "已锁定[${row.dueLabel}]｜2分钟起手：${row.firstStep.take(24)}", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showImportAndFragmentEditor(prefill: String) {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        val edit = ClaudeTheme.makeEditText(this, dark, "粘贴外部 Gemini 回复 /【语锚指令】或直接记 1 句碎片…").apply {
            minLines = 3
            if (prefill.isNotEmpty()) setText(prefill)
        }
        box.addView(edit)

        AlertDialog.Builder(this)
            .setTitle("导入外部口令 / 随手记碎片")
            .setView(box)
            .setPositiveButton("核销【语锚指令】") { _, _ ->
                val raw = edit.text.toString().trim()
                val dir = AgentProtocol.parseYumaoDirective(raw)
                if (dir == null) {
                    Toast.makeText(this, "未检测到标准【语锚指令】行；若只是碎片请点左侧「存入碎片」", Toast.LENGTH_LONG).show()
                } else {
                    val (_, msg, badges) = YumaoApiAgent.executeDirective(this, dir)
                    YumaoDb.get(this).appendChatMessage("assistant", msg, toolBadges = badges, moodTag = "外部核销")
                    refreshHeader(); refreshTimerBanner(); refreshChatList()
                }
            }
            .setNeutralButton("存入碎片") { _, _ ->
                val raw = edit.text.toString().trim()
                if (raw.isNotEmpty()) {
                    YumaoDb.get(this).saveMemory("fragment", raw.take(32), raw)
                    Toast.makeText(this, "已记入碎片库，将自动带入晚间复盘", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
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
        AlertDialog.Builder(this)
            .setTitle("检测到剪贴板【语锚指令】")
            .setMessage("内容：${dir.rawMatched}\n\n是否立即交由双裁判核销并记入数据库？")
            .setPositiveButton("核销执行") { _, _ ->
                clipDialogShowing = false
                val (_, msg, badges) = YumaoApiAgent.executeDirective(this, dir)
                YumaoDb.get(this).appendChatMessage("assistant", msg, toolBadges = badges, moodTag = "剪贴板核销")
                refreshHeader(); refreshTimerBanner(); refreshChatList()
            }
            .setNegativeButton("暂不导入") { _, _ -> clipDialogShowing = false }
            .setOnDismissListener { clipDialogShowing = false }
            .show()
    }

    private fun readClipboardSafely(): String = runCatching {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        if (!cm.hasPrimaryClip()) return ""
        cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty().trim()
    }.getOrDefault("")

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7001)
        }
    }
}
