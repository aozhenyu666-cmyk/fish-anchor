package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.Agent2ApiClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LiveHardwareSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.UsageStatsCollector
import java.util.UUID

/**
 * Five-in-One Calm Porcelain Native Enforcer Gate (replaces BlockGateActivity & legacy LiveEnforcerGateActivity):
 * 1) MODE_LIVE_REQUIRED: hardware-verified Live drop (15s/30s); auto-dismisses within 1s on reconnect.
 * 2) MODE_SILENT_FENCE: left bound target app >= 15s during SILENT_SINGLE_APP posture.
 * 3) MODE_HARD_BLOCK: pure entertainment pause + bank redeem + Hybrid 6m research pass (search query + screen share).
 * 4) MODE_IDLE_ICEBREAKER: 15m work idle with MAINLINE decay >= 50 (L1 10m / L0 2m, zero 60m snooze).
 * 5) MODE_NIGHT_CURFEW: 23:30-06:30 hard lock (tomorrow bookmark + screen off) & MODE_A11Y_REPAIR.
 * Bottom embeds the clean 4x2 study whitelist launch grid.
 */
class EnforcerGateActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var mode = MODE_HARD_BLOCK
    private var targetPkg = ""
    private var targetLabel = ""
    private var reasonText = ""
    private var matterId = ""
    private var isHybrid = false

    private val autoDismissTicker = object : Runnable {
        override fun run() {
            when (mode) {
                MODE_LIVE_REQUIRED -> {
                    if (LiveHardwareSensor.sample(this@EnforcerGateActivity).liveOnline) {
                        Toast.makeText(this@EnforcerGateActivity, "Gemini Live 已恢复，门禁解除", Toast.LENGTH_SHORT).show()
                        finish()
                        return
                    }
                }
                MODE_A11Y_REPAIR -> {
                    if (AnchorA11yService.isEnabledInSettings(this@EnforcerGateActivity)) {
                        Toast.makeText(this@EnforcerGateActivity, "无障碍守卫已恢复", Toast.LENGTH_SHORT).show()
                        finish()
                        return
                    }
                }
            }
            main.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isShowing = true
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
                (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.requestDismissKeyguard(this, null)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
            }
        }

        mode = intent.getStringExtra(EXTRA_MODE).orEmpty().ifBlank { MODE_HARD_BLOCK }
        targetPkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        targetLabel = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { targetPkg.substringAfterLast('.') }
        reasonText = intent.getStringExtra(EXTRA_REASON).orEmpty().ifBlank { "当前时段受守卫保护" }
        matterId = intent.getStringExtra(EXTRA_MATTER_ID).orEmpty()
        isHybrid = intent.getBooleanExtra(EXTRA_IS_HYBRID, false)

        val root = buildContent()
        setContentView(root)
        setupLightSystemBars()
        main.postDelayed(autoDismissTicker, 1_000L)
    }

    override fun onDestroy() {
        main.removeCallbacks(autoDismissTicker)
        isShowing = false
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (mode == MODE_HARD_BLOCK || mode == MODE_IDLE_ICEBREAKER) {
            goMain("p01")
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildContent(): View {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#C7DDF2"), Color.parseColor("#F5F6F8"), Color.parseColor("#F5F6F8")),
            )
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(48), dp(20), dp(28))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(26), dp(22), dp(22))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Color.WHITE) }
            elevation = dp(6).toFloat()
        }

        val (eyebrowText, headingText) = when (mode) {
            MODE_LIVE_REQUIRED -> "有声护航 · Live 掉线" to (targetLabel.ifBlank { "请重连 Gemini Live" })
            MODE_SILENT_FENCE -> "静默围栏 · 离开目标" to (targetLabel.ifBlank { "返回目标工作 App" })
            MODE_IDLE_ICEBREAKER -> "主线衰减 · 15m 破冰" to (targetLabel.ifBlank { "推进 1 条高优主线" })
            MODE_NIGHT_CURFEW -> "深夜护眠 · 23:30 硬锁" to "留 1 句明早首步书签"
            MODE_A11Y_REPAIR -> "守卫中断 · 需修复" to "重开无障碍守卫"
            else -> (if (isHybrid) "混合应用 · 定向调研" else "娱乐守卫 · 暂停进入") to targetLabel
        }

        card.addView(TextView(this).apply {
            text = eyebrowText
            setTextColor(Color.parseColor("#838B9A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
        })
        card.addView(TextView(this).apply {
            text = headingText
            setTextColor(Color.parseColor("#14171F"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        })
        card.addView(TextView(this).apply {
            text = reasonText
            setTextColor(Color.parseColor("#4E5563"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, 0, 0, dp(18))
        })

        when (mode) {
            MODE_LIVE_REQUIRED -> {
                card.addView(primaryBtn("满弹药重连 Gemini Live") {
                    Thread { Agent2ApiClient.launchLiveWithModality(applicationContext, "DESK_PEN") }.start()
                })
                card.addView(linkBtn("终止切片回 IDLE（记 0 进度，须选原因）") { showAbortReasonDialog() })
            }
            MODE_SILENT_FENCE -> {
                card.addView(primaryBtn("返回目标 App：$targetLabel") {
                    launchPackage(targetPkg)
                    finish()
                })
                card.addView(linkBtn("终止切片回 IDLE（记 0 进度，须选原因）") { showAbortReasonDialog() })
            }
            MODE_IDLE_ICEBREAKER -> {
                card.addView(primaryBtn("开跑 L1 · 10m 推进") {
                    MicroBlockService.startOrResume(applicationContext, matterId.ifBlank { null }, "MAINLINE_SLICE", targetLabel, "", 10, "留书签或交卷")
                    goMain("p04")
                })
                card.addView(secondaryBtn("起不动 · 降档 L0（2m 破冰）") {
                    MicroBlockService.startOrResume(applicationContext, matterId.ifBlank { null }, "MAINLINE_SLICE", "2m 破冰：$targetLabel", "", 2, "只写 1 行就过")
                    goMain("p04")
                })
            }
            MODE_NIGHT_CURFEW -> {
                val input = EditText(this).apply {
                    hint = "明早坐下第 1 步物理动作（如：打开资料分析 P14）"
                    setTextColor(Color.parseColor("#14171F"))
                    setHintTextColor(Color.parseColor("#838B9A"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Color.parseColor("#F2F4F7")) }
                }
                card.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
                card.addView(primaryBtn("存好明早书签，去睡觉") {
                    val bm = input.text.toString().trim()
                    if (bm.length < 3) {
                        Toast.makeText(this, "先写至少 3 个字再睡", Toast.LENGTH_SHORT).show()
                        return@primaryBtn
                    }
                    val db = NextDb.get(this)
                    val top = db.listMatters(lane = "MAINLINE").firstOrNull()
                    if (top != null) db.touchMatterProgress(top.id, nextStepOverride = bm, addSlot = 0)
                    NextPrefs.setOutdoorBookmark(this, bm)
                    Toast.makeText(this, "已存书签，晚安", Toast.LENGTH_SHORT).show()
                    finishAffinity()
                })
            }
            MODE_A11Y_REPAIR -> {
                card.addView(primaryBtn("前往系统设置重开无障碍") {
                    runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                })
            }
            else -> {
                card.addView(primaryBtn("返回「此刻」继续推进") { goMain("p01") })
                if (isHybrid) {
                    val resMin = RuntimePolicyStore.load(this).hybridResearchMin
                    card.addView(secondaryBtn("定向调研 ${resMin}m（填搜索词 + 开读屏）") { showHybridResearchDialog(resMin) })
                }
                card.addView(linkBtn("用银行兑 5m 临时通行（余 ${NextPrefs.breakBankMin(this)}m / 120m）") { attemptRedeem() })
            }
        }

        col.addView(card)

        // Bottom 4x2 study whitelist launch grid (ported from Sanctuary)
        col.addView(TextView(this).apply {
            text = "学习白名单直通"
            setTextColor(Color.parseColor("#838B9A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(4), dp(18), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        col.addView(buildWhitelistGrid())

        scroll.addView(col)
        return scroll
    }

    private fun buildWhitelistGrid(): View {
        val gridWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(14), dp(12), dp(10))
            background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(Color.WHITE) }
            elevation = dp(3).toFloat()
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val grid = GridLayout(this).apply { columnCount = 4 }
        val deepTutorUrl = RuntimePolicyStore.load(this).agent2Api.deepTutorUrl
        val items = listOf(
            "Gemini" to { Thread { Agent2ApiClient.launchLiveWithModality(applicationContext, "IGNITE") }.start() },
            "粉笔" to { launchPackage("com.fenbi.android.servant") },
            "Obsidian" to { launchPackage("md.obsidian") },
            "四库" to {
                if (deepTutorUrl.isNotBlank()) runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(deepTutorUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                else Toast.makeText(this, "请先在「守卫」填 DeepTutor 地址", Toast.LENGTH_SHORT).show()
            },
            "网盘" to { launchPackage("com.baidu.netdisk") },
            "WPS" to { launchPackage("cn.wps.moffice_eng") },
            "Anki" to { launchPackage("com.ichi2.anki") },
            "主台" to { goMain("p01") },
        )
        items.forEach { (label, action) ->
            val cell = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#14171F"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(Color.parseColor("#F2F4F7")) }
                setPadding(dp(4), dp(12), dp(4), dp(12))
                setOnClickListener { action() }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(cell, lp)
        }
        gridWrap.addView(grid)
        return gridWrap
    }

    private fun primaryBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); paint.isFakeBoldText = true
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50))
        background = GradientDrawable().apply { cornerRadius = dp(999).toFloat(); setColor(Color.parseColor("#14171F")) }
        setOnClickListener { onClick() }
    }

    private fun secondaryBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#2563EB"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); paint.isFakeBoldText = true
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)).apply { topMargin = dp(10) }
        background = GradientDrawable().apply { cornerRadius = dp(999).toFloat(); setColor(Color.parseColor("#EAF2FF")) }
        setOnClickListener { onClick() }
    }

    private fun linkBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#4E5563"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(8), dp(14), dp(8), dp(4))
        setOnClickListener { onClick() }
    }

    private fun showAbortReasonDialog() {
        val reasons = arrayOf("真有急事/被打断", "题目/环境卡死需要换切口", "精力耗尽先休息", "刚开错姿态")
        AlertDialog.Builder(this)
            .setTitle("选 1 个真实中断原因（记 0 进度）")
            .setItems(reasons) { _, which ->
                val db = NextDb.get(this)
                val slot = db.getActiveSlot()
                val mid = slot.matterId
                if (!mid.isNullOrBlank()) {
                    val streak = db.bumpMatterFailStreak(mid)
                    db.insertFragmentIgnoreDup(
                        FragmentRow(
                            id = "ab_${UUID.randomUUID().toString().take(8)}",
                            matterId = mid,
                            source = "user_note",
                            summary = "切片中断：${reasons[which]}",
                            rawContent = reasons[which],
                            createdMs = System.currentTimeMillis(),
                        ),
                    )
                    if (streak >= 2) {
                        Toast.makeText(this, "连续 2 次中断，主线已标 BLOCKED 建议开 5m Live 拆弹", Toast.LENGTH_LONG).show()
                    }
                }
                MicroBlockService.stopToIdle(this)
                goMain("p01")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showHybridResearchDialog(resMin: Int) {
        val input = EditText(this).apply { hint = "要查的具体关键词（如：资料分析基期差）" }
        AlertDialog.Builder(this)
            .setTitle("定向调研 ${resMin}m（仅限查此词）")
            .setView(input)
            .setPositiveButton("开读屏并放行") { _, _ ->
                val q = input.text.toString().trim()
                if (q.length < 2) {
                    Toast.makeText(this, "请先填写具体搜索词", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val until = System.currentTimeMillis() + resMin * 60_000L
                NextPrefs.setHybridResearchPass(this, targetPkg, q, until)
                RefreezeAlarmReceiver.scheduleHybridResearchEnd(this, until)
                Thread { Agent2ApiClient.launchLiveWithModality(applicationContext, "GREY_SCREEN") }.start()
                launchPackage(targetPkg)
                finish()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun attemptRedeem() {
        val policy = RuntimePolicyStore.load(this)
        val dayMode = RuntimePolicyStore.currentDayMode(this)
        val quote = RewardRedemptionEngine.quote(
            requestedPassMin = 5,
            currentBankMin = NextPrefs.breakBankMin(this),
            dayMode = dayMode,
            policy = policy,
            entTotalTodaySec = UsageStatsCollector.getTodayTotalEntertainmentSec(this),
            globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(this),
        )
        if (!quote.allowed) {
            Toast.makeText(this, quote.rejectReason, Toast.LENGTH_LONG).show()
            return
        }
        NextPrefs.addBreakBankMin(this, -quote.bankCostMin)
        EntertainmentFreezeController.grantSingleAppPass(this, targetPkg, quote.grantedPassMin, quote.cooldownAfterMin) { _, msg ->
            runOnUiThread {
                Toast.makeText(this, "$targetLabel：$msg（扣 ${quote.bankCostMin}m）", Toast.LENGTH_SHORT).show()
                launchPackage(targetPkg)
                finish()
            }
        }
    }

    private fun launchPackage(pkg: String) {
        if (pkg.isBlank()) return
        packageManager.getLaunchIntentForPackage(pkg)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(it) }
        }
    }

    private fun goMain(tab: String) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("open_tab", tab)
        })
        finish()
    }

    private fun setupLightSystemBars() {
        if (isFinishing || isDestroyed) return
        runCatching {
            val w = window ?: return
            @Suppress("DEPRECATION") w.statusBarColor = Color.parseColor("#C7DDF2")
            @Suppress("DEPRECATION") w.navigationBarColor = Color.parseColor("#F5F6F8")
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.decorView.post {
                    if (isFinishing || isDestroyed) return@post
                    runCatching {
                        w.insetsController?.let { ic ->
                            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                            ic.setSystemBarsAppearance(mask, mask)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val MODE_LIVE_REQUIRED = "LIVE_REQUIRED"
        const val MODE_SILENT_FENCE = "SILENT_FENCE"
        const val MODE_HARD_BLOCK = "HARD_BLOCK"
        const val MODE_IDLE_ICEBREAKER = "IDLE_ICEBREAKER"
        const val MODE_NIGHT_CURFEW = "NIGHT_CURFEW"
        const val MODE_A11Y_REPAIR = "A11Y_REPAIR"

        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_PKG = "extra_pkg"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_MATTER_ID = "extra_matter_id"
        const val EXTRA_IS_HYBRID = "extra_is_hybrid"

        @Volatile var isShowing = false
            private set

        fun launchMode(
            context: Context,
            mode: String,
            pkg: String = "",
            label: String = "",
            reason: String = "",
            matterId: String = "",
            isHybrid: Boolean = false,
        ) {
            val intent = Intent(context, EnforcerGateActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_PKG, pkg)
                putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_REASON, reason)
                putExtra(EXTRA_MATTER_ID, matterId)
                putExtra(EXTRA_IS_HYBRID, isHybrid)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
