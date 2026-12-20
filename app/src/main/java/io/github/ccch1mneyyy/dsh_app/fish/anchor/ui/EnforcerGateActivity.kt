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
import android.transition.TransitionManager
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
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrickStateSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingVerifyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OffscreenBrickEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.Agent2ApiClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GrayscaleDetoxController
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
    private var brickClockTv: TextView? = null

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
                MODE_OFFSCREEN_BRICK -> {
                    val now = System.currentTimeMillis()
                    val ends = NextPrefs.brickEndsMs(this@EnforcerGateActivity)
                    if (ends <= now) {
                        if (NextPrefs.brickReceiptLoggedForEndsMs(this@EnforcerGateActivity) != ends && ends > 0L) {
                            NextPrefs.setBrickReceiptLoggedForEndsMs(this@EnforcerGateActivity, ends)
                            val durMin = RuntimePolicyStore.load(this@EnforcerGateActivity).brickDurationMin.coerceIn(5, 25)
                            NextDb.get(this@EnforcerGateActivity).insertFragmentIgnoreDup(
                                FragmentRow("brk_${UUID.randomUUID().toString().take(8)}", null, "slot_receipt", summary = "[OFFSCREEN_BRICK] 强制离屏完成 ${durMin}m", rawContent = "DURATION_MIN:0\n$reasonText", isResolved = true, createdMs = TestClock.nowMs(this@EnforcerGateActivity)),
                            )
                        }
                        NextPrefs.clearBrick(this@EnforcerGateActivity)
                        GrayscaleDetoxController.setGrayscale(this@EnforcerGateActivity, false, "变砖归零")
                        Toast.makeText(this@EnforcerGateActivity, "离屏静默完成，欢迎回来", Toast.LENGTH_SHORT).show()
                        finish()
                        return
                    }
                    brickClockTv?.text = OffscreenBrickEngine.formatRemainingClock(ends - now)
                }
            }
            main.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        applyIntentAndRender(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            applyIntentAndRender(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        isShowing = true
        main.removeCallbacks(autoDismissTicker)
        main.postDelayed(autoDismissTicker, 1_000L)
    }

    private var breathClockTv: TextView? = null
    private var breathUnlockBtn: TextView? = null
    private var breathSecLeft = 0

    private val breathTicker = object : Runnable {
        override fun run() {
            if (breathSecLeft <= 0) {
                breathClockTv?.text = "已缓好"
                breathUnlockBtn?.apply {
                    isEnabled = true
                    alpha = 1f
                    text = "申请临时放行 ›"
                }
                return
            }
            breathClockTv?.apply {
                text = "${breathSecLeft}秒"
                animate().scaleX(if (breathSecLeft % 2 == 0) 1.07f else 0.94f).scaleY(if (breathSecLeft % 2 == 0) 1.07f else 0.94f).setDuration(820L).start()
            }
            breathUnlockBtn?.text = "先缓 ${breathSecLeft}s 再决定"
            breathSecLeft -= 1
            main.postDelayed(this, 1_000L)
        }
    }

    override fun onPause() {
        isShowing = false
        main.removeCallbacks(autoDismissTicker)
        main.removeCallbacks(breathTicker)
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacks(autoDismissTicker)
        main.removeCallbacks(breathTicker)
        isShowing = false
        super.onDestroy()
    }

    private fun applyIntentAndRender(src: Intent) {
        mode = src.getStringExtra(EXTRA_MODE).orEmpty().ifBlank { MODE_HARD_BLOCK }
        targetPkg = src.getStringExtra(EXTRA_PKG).orEmpty()
        targetLabel = src.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { targetPkg.substringAfterLast('.') }
        reasonText = src.getStringExtra(EXTRA_REASON).orEmpty().ifBlank { "当前时段受守卫保护" }
        matterId = src.getStringExtra(EXTRA_MATTER_ID).orEmpty()
        isHybrid = src.getBooleanExtra(EXTRA_IS_HYBRID, false)
        brickClockTv = null
        breathClockTv = null
        breathUnlockBtn = null
        main.removeCallbacks(breathTicker)
        setContentView(buildContent())
        setupLightSystemBars()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (mode == MODE_OFFSCREEN_BRICK) return
        if (mode == MODE_HARD_BLOCK || mode == MODE_IDLE_ICEBREAKER) {
            goMain("p01")
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildContent(): View {
        if (mode == MODE_OFFSCREEN_BRICK) return buildOffscreenBrickView()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#8BB8DE"), Color.parseColor("#FBF9F6"), Color.parseColor("#FBF9F6")),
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
            MODE_LIVE_REQUIRED -> "有声护航" to (targetLabel.ifBlank { "重连 Live" })
            MODE_SILENT_FENCE -> "静默围栏" to (targetLabel.ifBlank { "返回目标" })
            MODE_IDLE_ICEBREAKER -> "主线衰减" to (targetLabel.ifBlank { "15m 破冰" })
            MODE_NIGHT_CURFEW -> "深夜护眠" to "明早首步"
            MODE_A11Y_REPAIR -> "守卫中断" to "重开无障碍"
            MODE_MICRO_PING -> "及时汇报" to "推进哪一步"
            MODE_DIARY_CHECKIN -> "今朝日记" to "独立拍照打卡"
            MODE_RANDOM_BOX -> "随机抽查" to (targetLabel.ifBlank { "3 分钟清脑" })
            else -> (if (isHybrid) "滑坡灰区" else "娱乐暂停") to targetLabel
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
                card.addView(primaryBtn("开跑 15m 推进") {
                    MicroBlockService.startOrResume(applicationContext, matterId.ifBlank { null }, "MAINLINE_SLICE", targetLabel, "", 15, "留书签或交卷")
                    goMain("p04")
                })
                card.addView(secondaryBtn("切细 · 3m 只挑 1 个错") {
                    MicroBlockService.startOrResume(applicationContext, matterId.ifBlank { null }, "MAINLINE_SLICE", "3m 切细：$targetLabel", "", 3, "留 1 行停手书签")
                    goMain("p04")
                })
                card.addView(linkBtn("语音 2m（带简报进 Gemini 理线）") {
                    Thread { Agent2ApiClient.launchLiveWithModality(applicationContext, "OUTDOOR") }.start()
                    finish()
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
                card.addView(primaryBtn("一键软重启无障碍") {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.A11ySelfHealer.attemptSoftRestartA11y(applicationContext, "gate_manual") { ok, msg ->
                        runOnUiThread {
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                            if (ok) finish()
                        }
                    }
                })
                card.addView(secondaryBtn("前往系统设置重开无障碍") {
                    runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                })
                card.addView(linkBtn("回主台「权限中心」查看全部 8 项 ›") { goMain("perms") })
            }
            MODE_DIARY_CHECKIN -> {
                card.addView(primaryBtn("打开今朝日记打卡") { goMain("calendar") })
            }
            MODE_MICRO_PING -> {
                val input = EditText(this).apply {
                    hint = "写具体动作或题号（有效 +2 积分）"
                    setTextColor(Color.parseColor("#14171F"))
                    setHintTextColor(Color.parseColor("#8E929B"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Color.parseColor("#F3EFEA")) }
                }
                card.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
                card.addView(primaryBtn("提交汇报（+2 积分）") {
                    val now = System.currentTimeMillis()
                    val hk = MicroPingCheckinEngine.hourBucketKey(now)
                    val v = MicroPingCheckinEngine.verifyAndCredit(
                        MicroPingVerifyInput(
                            rawReply = input.text.toString(),
                            recentReplies = NextPrefs.recentMicroPingReplies(this),
                            hourlyEarnedCount = NextPrefs.microPingHourlyEarned(this, hk),
                            lastEarnedWallMs = NextPrefs.microPingLastEarnedMs(this),
                            nowWallMs = now,
                        ),
                    )
                    Toast.makeText(this, v.reason, Toast.LENGTH_LONG).show()
                    if (v.passed) {
                        NextPrefs.appendMicroPingReply(this, v.normalizedReply)
                        if (v.earnedPoints > 0) {
                            NextPrefs.addBreakBankMin(this, v.earnedPoints)
                            NextPrefs.setMicroPingHourlyEarned(this, hk, v.hourlyEarnedAfter, now)
                        }
                        NextDb.get(this).insertFragmentIgnoreDup(
                            FragmentRow("mp_${UUID.randomUUID().toString().take(8)}", null, "micro_ping", summary = "[汇报] ${v.normalizedReply}".take(120), rawContent = v.normalizedReply, isResolved = true, createdMs = now),
                        )
                        finish()
                    }
                })
                card.addView(linkBtn("回「此刻」直接开跑 10m") { goMain("p01") })
            }
            MODE_RANDOM_BOX -> {
                card.addView(primaryBtn("执行这一项") {
                    if (matterId == "MEDITATE_3M") {
                        MicroBlockService.startOrResume(applicationContext, null, "MAINLINE_SLICE", "3m 放空冥想", "", 3, "深呼吸后回桌面")
                        goMain("p04")
                    } else {
                        goMain("p01")
                    }
                })
                card.addView(linkBtn("已处理，关闭") { finish() })
            }
            else -> {
                val policy = RuntimePolicyStore.load(this)
                val now = TestClock.nowMs(this)
                val dayKey = NextDb.todayKey(now)
                val usedFree = NextPrefs.bufferPassesUsedToday(this, dayKey)
                val freeLeft = (policy.threeTier.bufferDailyMaxPasses - usedFree).coerceAtLeast(0)
                val sameCdMs = policy.threeTier.bufferSameAppCooldownMin * 60_000L
                val lastEnd = NextPrefs.sameAppLastPassEndMs(this, targetPkg)
                val inSameCd = lastEnd > 0L && (now - lastEnd) in 0L until sameCdMs
                val useBreathGate = isHybrid && policy.breathingGateEnabled

                if (useBreathGate) {
                    val halo = TextView(this).apply {
                        text = "8秒"
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                        paint.isFakeBoldText = true
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.parseColor("#6D9B93"))
                            setStroke(dp(6), Color.parseColor("#BFE0DA"))
                        }
                    }
                    breathClockTv = halo
                    val haloWrap = LinearLayout(this).apply {
                        gravity = Gravity.CENTER
                        setPadding(0, dp(4), 0, dp(14))
                        addView(halo, LinearLayout.LayoutParams(dp(110), dp(110)))
                    }
                    card.addView(haloWrap)
                }

                card.addView(primaryBtn("回「此刻」挑错 3m") { goMain("p01") })

                val subPanel = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = View.GONE
                    setPadding(0, dp(10), 0, 0)
                }
                if (isHybrid) {
                    if (freeLeft > 0 && !inSameCd) {
                        val freeMin = policy.threeTier.bufferSinglePassMin
                        subPanel.addView(secondaryBtn("开启免费 ${freeMin}m 短窗（剩 ${freeLeft} 次）") {
                            val endMs = TestClock.nowMs(this) + freeMin * 60_000L
                            NextPrefs.incrementBufferPassToday(this, dayKey, targetPkg, endMs)
                            EntertainmentFreezeController.grantSingleAppPass(this, targetPkg, freeMin, policy.threeTier.bufferSameAppCooldownMin) { _, msg ->
                                runOnUiThread {
                                    Toast.makeText(this, "$targetLabel：$msg（免费短窗）", Toast.LENGTH_SHORT).show()
                                    launchPackage(targetPkg)
                                    finish()
                                }
                            }
                        })
                    }
                    val resMin = policy.hybridResearchMin
                    subPanel.addView(secondaryBtn("AI 标题判真（相关免费 ${resMin}m）") { runAiGreyRelevanceCheck(resMin) })
                    subPanel.addView(secondaryBtn("共享屏调研 ${resMin}m") { showHybridResearchDialog(resMin) })
                    subPanel.addView(linkBtn("花 ${policy.greyRenewCostPts} 积分续 ${policy.greyRenewMin}m（余 ${NextPrefs.breakBankMin(this)}/120）") { attemptRedeem(policy.greyRenewMin, policy.greyRenewCostPts) })
                } else {
                    subPanel.addView(secondaryBtn("用积分兑 5m（余 ${NextPrefs.breakBankMin(this)}/120）") { attemptRedeem(5, 0) })
                    subPanel.addView(linkBtn("用积分兑 10m") { attemptRedeem(10, 0) })
                }
                val expandBtn = linkBtn(if (useBreathGate) "先缓 8s 再决定" else "申请临时放行 ›") {
                    TransitionManager.beginDelayedTransition(card)
                    subPanel.visibility = if (subPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                }
                if (useBreathGate) {
                    expandBtn.isEnabled = false
                    expandBtn.alpha = 0.45f
                    breathUnlockBtn = expandBtn
                    breathSecLeft = 8
                    main.post(breathTicker)
                }
                card.addView(expandBtn)
                card.addView(subPanel)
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

    private fun buildOffscreenBrickView(): View {
        val now = System.currentTimeMillis()
        val ends = NextPrefs.brickEndsMs(this).let { if (it > now) it else now + 10 * 60_000L }
        val emUsed = NextPrefs.brickEmergencyUsed(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(96), dp(28), dp(52))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#15171C"), Color.parseColor("#1E222A")),
            )
        }
        root.addView(TextView(this).apply {
            text = "静默离屏"
            setTextColor(Color.parseColor("#8E95A4"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            letterSpacing = 0.12f
        })
        val clock = TextView(this).apply {
            text = OffscreenBrickEngine.formatRemainingClock(ends - now)
            setTextColor(Color.parseColor("#F5F1E9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 68f)
            paint.isFakeBoldText = true
            fontFeatureSettings = "tnum"
            setPadding(0, dp(24), 0, dp(16))
        }
        brickClockTv = clock
        root.addView(clock)
        root.addView(TextView(this).apply {
            text = reasonText.ifBlank { "把手机扣在桌上，喝水 / 走动 / 拿纸笔" }
            setTextColor(Color.parseColor("#C7CCD6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            setLineSpacing(dp(6).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        })
        val emBtn = TextView(this).apply {
            text = if (emUsed) "本轮 1 分钟紧急口已用完" else "紧急使用 1 分钟（本轮仅 1 次）"
            gravity = Gravity.CENTER
            setTextColor(if (emUsed) Color.parseColor("#6B7280") else Color.parseColor("#F5F1E9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            paint.isFakeBoldText = true
            isEnabled = !emUsed
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(if (emUsed) Color.parseColor("#252932") else Color.parseColor("#313642"))
            }
            setOnClickListener {
                val curNow = System.currentTimeMillis()
                val snap = BrickStateSnapshot(
                    active = true,
                    endsMs = NextPrefs.brickEndsMs(this@EnforcerGateActivity),
                    emergencyUsed = NextPrefs.brickEmergencyUsed(this@EnforcerGateActivity),
                    emergencyEndsMs = NextPrefs.brickEmergencyEndsMs(this@EnforcerGateActivity),
                    reason = NextPrefs.brickReason(this@EnforcerGateActivity),
                )
                val emMs = TestClock.scaleDurationMs(this@EnforcerGateActivity, 60_000L, minMs = 6_000L)
                val next = OffscreenBrickEngine.useEmergencyHatch(snap, curNow, emMs)
                if (next == null) {
                    Toast.makeText(this@EnforcerGateActivity, "本轮紧急口已用完", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                NextPrefs.saveBrickSnapshot(this@EnforcerGateActivity, next.endsMs, next.emergencyUsed, next.emergencyEndsMs, next.reason)
                val wallTrigger = System.currentTimeMillis() + emMs
                RefreezeAlarmReceiver.scheduleBrickEmergencyEnd(this@EnforcerGateActivity, wallTrigger)
                GrayscaleDetoxController.setGrayscale(this@EnforcerGateActivity, false, "紧急1m放行")
                Toast.makeText(this@EnforcerGateActivity, "紧急放行已开启，到期自动拉回", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        root.addView(emBtn)
        return root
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
        val configured = NextPrefs.studyToolPackages(this)
            .filterNot { it == ProtectedAppPolicy.GEMINI_PACKAGE }
            .filter { packageManager.getLaunchIntentForPackage(it) != null }
            .take(3)
        val items = ArrayList<Pair<String, () -> Unit>>()
        items.add("Gemini" to { Thread { Agent2ApiClient.launchLiveWithModality(applicationContext, "IGNITE") }.start() })
        configured.forEach { pkg ->
            val lbl = UsageStatsCollector.resolveLabel(packageManager, pkg).take(5)
            items.add(lbl to { launchPackage(pkg) })
        }
        val fallbackPresets = listOf(
            "Boss直聘" to "com.hpbr.bosszhipin",
            "Obsidian" to "md.obsidian",
            "邮箱" to "com.tencent.androidqqmail",
        )
        for ((lbl, pkg) in fallbackPresets) {
            if (items.size >= 4) break
            if (items.none { it.first == lbl }) items.add(lbl to { launchPackage(pkg) })
        }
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

    private fun runAiGreyRelevanceCheck(resMin: Int) {
        Toast.makeText(this, "正在核验当前标题是否服务主线...", Toast.LENGTH_SHORT).show()
        Thread({
            val topTitle = NextDb.get(applicationContext).listMatters(lane = "MAINLINE").firstOrNull()?.title ?: "找工作"
            val (relevant, why) = Agent2ApiClient.judgeGreyAppRelevance(applicationContext, targetLabel, reasonText, topTitle)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (relevant) {
                    val until = System.currentTimeMillis() + resMin * 60_000L
                    NextPrefs.setHybridResearchPass(this, targetPkg, why.take(60), until)
                    RefreezeAlarmReceiver.scheduleHybridResearchEnd(this, until)
                    Toast.makeText(this, "判真通过（$why）· 免费放行 ${resMin}m", Toast.LENGTH_SHORT).show()
                    launchPackage(targetPkg)
                    finish()
                } else {
                    Toast.makeText(this, "未放行：$why（可花积分续时或回「此刻」）", Toast.LENGTH_LONG).show()
                }
            }
        }, "GreyAiJudge").start()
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

    private fun attemptRedeem(reqMin: Int = 5, fixedGreyCost: Int = 0) {
        val policy = RuntimePolicyStore.load(this)
        val now = TestClock.nowMs(this)
        val diaryPending = !isHybrid && DispatchGovernor.isDiaryCheckinRequiredNow(now, NextPrefs.diaryDoneDay(this) == NextDb.todayKey(now), policy.diaryCheckinMinute)
        if (isHybrid && fixedGreyCost > 0) {
            val bal = NextPrefs.breakBankMin(this)
            if (bal < fixedGreyCost) {
                Toast.makeText(this, "积分不足（需 $fixedGreyCost，当前 $bal/120）", Toast.LENGTH_LONG).show()
                return
            }
            NextPrefs.addBreakBankMin(this, -fixedGreyCost)
            EntertainmentFreezeController.grantSingleAppPass(this, targetPkg, reqMin, 15) { _, msg ->
                runOnUiThread {
                    Toast.makeText(this, "$targetLabel：$msg（-$fixedGreyCost 积分）", Toast.LENGTH_SHORT).show()
                    launchPackage(targetPkg)
                    finish()
                }
            }
            return
        }
        val dayMode = RuntimePolicyStore.currentDayMode(this)
        val quote = RewardRedemptionEngine.quote(
            requestedPassMin = reqMin,
            currentBankMin = NextPrefs.breakBankMin(this),
            dayMode = dayMode,
            policy = policy,
            entTotalTodaySec = UsageStatsCollector.getTodayTotalEntertainmentSec(this),
            globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(this),
            nowMs = now,
            diaryRequiredPending = diaryPending,
        )
        if (!quote.allowed) {
            Toast.makeText(this, quote.rejectReason, Toast.LENGTH_LONG).show()
            return
        }
        NextPrefs.addBreakBankMin(this, -quote.bankCostMin)
        EntertainmentFreezeController.grantSingleAppPass(this, targetPkg, quote.grantedPassMin, quote.cooldownAfterMin) { _, msg ->
            runOnUiThread {
                Toast.makeText(this, "$targetLabel：$msg（扣 ${quote.bankCostMin} 积分）", Toast.LENGTH_SHORT).show()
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
            val darkBrick = mode == MODE_OFFSCREEN_BRICK
            @Suppress("DEPRECATION")
            w.statusBarColor = Color.parseColor(if (darkBrick) "#15171C" else "#8BB8DE")
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.parseColor(if (darkBrick) "#1E222A" else "#FBF9F6")
            if (!darkBrick) {
                @Suppress("DEPRECATION")
                w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.decorView.post {
                    if (isFinishing || isDestroyed) return@post
                    runCatching {
                        w.insetsController?.let { ic ->
                            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                            ic.setSystemBarsAppearance(if (darkBrick) 0 else mask, mask)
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
        const val MODE_MICRO_PING = "MICRO_PING"
        const val MODE_DIARY_CHECKIN = "DIARY_CHECKIN"
        const val MODE_RANDOM_BOX = "RANDOM_BOX"
        const val MODE_OFFSCREEN_BRICK = "OFFSCREEN_BRICK"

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
