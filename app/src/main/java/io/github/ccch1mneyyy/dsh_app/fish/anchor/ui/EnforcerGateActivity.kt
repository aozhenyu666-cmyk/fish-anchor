package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.*
import android.widget.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.*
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
    private var mode = MODE_HARD_BLOCK; private var targetPkg = ""; private var targetLabel = ""
    private var reasonText = ""; private var matterId = ""; private var isHybrid = false; private var isUnclassified = false
    private var forcedMedDurSec = 90; private var medTotalDurSec = 90; private var medStartedWallMs = 0L
    private var medLastPhaseKey = ""; private var medFinished = false
    private var brickClockTv: TextView? = null; private var medHaloView: View? = null; private var medOuterGlowView: View? = null
    private var medProgressBar: ProgressBar? = null; private var medPhaseTv: TextView? = null; private var medClockTv: TextView? = null
    private var medDoneWrap: LinearLayout? = null; private var medEmergencyBtn: TextView? = null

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
                MODE_FORCED_MEDITATION -> tickForcedMeditation()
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
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MeditationCuePlayer.stopAll()
        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.stop()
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
        isUnclassified = src.getBooleanExtra(EXTRA_IS_UNCLASSIFIED, false)
        forcedMedDurSec = src.getIntExtra(EXTRA_DURATION_SEC, 90).coerceIn(30, 300)
        brickClockTv = null; breathClockTv = null; breathUnlockBtn = null
        medHaloView = null; medOuterGlowView = null; medProgressBar = null; medPhaseTv = null; medClockTv = null; medDoneWrap = null; medEmergencyBtn = null
        medFinished = false; medLastPhaseKey = ""; val nowWall = System.currentTimeMillis(); medStartedWallMs = nowWall
        var isMedReentry = false
        if (mode == MODE_FORCED_MEDITATION) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val existingEnds = NextPrefs.meditationEndsMs(this)
            if (existingEnds > nowWall) {
                isMedReentry = true
                medTotalDurSec = maxOf(medTotalDurSec, forcedMedDurSec)
                medStartedWallMs = (existingEnds - medTotalDurSec * 1000L).coerceAtMost(nowWall)
            } else {
                medTotalDurSec = forcedMedDurSec
                NextPrefs.setMeditationLock(this, nowWall + forcedMedDurSec * 1000L, false, 0L)
            }
        } else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        main.removeCallbacks(breathTicker)
        setContentView(buildContent())
        setupLightSystemBars()
        if (mode == MODE_FORCED_MEDITATION && !isMedReentry) {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MeditationCuePlayer.playCue(this, "start", NextPrefs.meditationSoundEnabled(this), NextPrefs.meditationHapticEnabled(this))
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakGuided(this, "放远手机，轻闭双眼，跟着呼吸节奏", true)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (mode == MODE_OFFSCREEN_BRICK) return
        if (mode == MODE_FORCED_MEDITATION) { if (medFinished) goMain("p01"); return }
        if (mode == MODE_HARD_BLOCK || mode == MODE_IDLE_ICEBREAKER || mode == MODE_UNLOCK_SERVE) { goMain("p01") }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildContent(): View {
        if (mode == MODE_OFFSCREEN_BRICK) return buildOffscreenBrickView()
        if (mode == MODE_FORCED_MEDITATION) return buildForcedMeditationView()
        val washColors = when (mode) {
            MODE_NIGHT_CURFEW -> intArrayOf(Color.parseColor("#182030"), Color.parseColor("#222C3F"))
            MODE_UNLOCK_SERVE -> intArrayOf(Color.parseColor("#6C9787"), Color.parseColor("#FBF9F6"), Color.parseColor("#FBF9F6"))
            MODE_HARD_BLOCK -> intArrayOf(Color.parseColor("#C58C72"), Color.parseColor("#FBF9F6"), Color.parseColor("#FBF9F6"))
            else -> intArrayOf(Color.parseColor("#8BB8DE"), Color.parseColor("#FBF9F6"), Color.parseColor("#FBF9F6"))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, washColors)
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
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Color.parseColor(if (mode == MODE_NIGHT_CURFEW) "#F5F2EC" else "#FFFFFF")) }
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
            MODE_UNLOCK_SERVE -> "海马体闪回" to (targetLabel.ifBlank { "接续上一棒" })
            else -> (if (isUnclassified) "未分类待分拣" else if (isHybrid) "滑坡灰区" else "娱乐暂停") to targetLabel
        }

        card.addView(TextView(this).apply { text = eyebrowText; setTextColor(Color.parseColor("#838B9A")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); gravity = Gravity.CENTER })
        card.addView(TextView(this).apply { text = headingText; setTextColor(Color.parseColor("#14171F")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f); paint.isFakeBoldText = true; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)) })
        card.addView(TextView(this).apply { text = reasonText; setTextColor(Color.parseColor("#4E5563")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); gravity = Gravity.CENTER; setLineSpacing(dp(4).toFloat(), 1f); setPadding(0, 0, 0, dp(18)) })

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
                    hint = "明早坐下第 1 步物理动作（如：打开资料分析 P14）"; setTextColor(Color.parseColor("#14171F")); setHintTextColor(Color.parseColor("#838B9A")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(dp(14), dp(12), dp(14), dp(12)); background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Color.parseColor("#F2F4F7")) }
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
                    GrayscaleDetoxController.setGrayscale(this@EnforcerGateActivity, false, "护眠收工恢复彩色")
                    Toast.makeText(this, "已存书签，晚安", Toast.LENGTH_SHORT).show()
                    finishAffinity()
                })
                card.addView(linkBtn("临时豁免 30 分钟（调试/紧急处理 · 恢复彩色）") {
                    NextPrefs.setCurfewBypassUntilMs(this@EnforcerGateActivity, System.currentTimeMillis() + 30 * 60_000L)
                    GrayscaleDetoxController.setGrayscale(this@EnforcerGateActivity, false, "临时豁免30m")
                    Toast.makeText(this, "已豁免 30 分钟并恢复彩色，不会锁死你", Toast.LENGTH_SHORT).show()
                    finish()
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
                    hint = "写具体动作或题号（有效 +4 积分）"; setTextColor(Color.parseColor("#14171F")); setHintTextColor(Color.parseColor("#8E929B")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(dp(14), dp(12), dp(14), dp(12)); background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Color.parseColor("#F3EFEA")) }
                }
                card.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
                card.addView(primaryBtn("提交汇报（+4 积分）") {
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
                    } else { goMain("p01") }
                })
                card.addView(linkBtn("已处理，关闭") { finish() })
            }
            MODE_UNLOCK_SERVE -> {
                card.addView(primaryBtn("趁手热 3m") {
                    MicroBlockService.startOrResume(applicationContext, matterId.ifBlank { null }, "MAINLINE_SLICE", "3m 接续：$targetLabel", "", 3, "留 1 行停手书签")
                    goMain("p04")
                })
                card.addView(secondaryBtn("带旧坑开 Live 90s") {
                    Thread { Agent2ApiClient.launchLiveWithModality(applicationContext, "DESK_PEN") }.start()
                    finish()
                })
                card.addView(linkBtn("90s 强制清脑") {
                    NextPrefs.setMeditationLock(this, System.currentTimeMillis() + 90_000L, false, 0L)
                    launchMode(this, MODE_FORCED_MEDITATION, label = "强制静心", reason = "闭眼清脑 90 秒后再接续主线", durationSec = 90)
                })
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

                if (isUnclassified && targetPkg.isNotBlank()) { card.addView(buildQuickClassifyRow()) }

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
                val hdPkg = ProtectedAppPolicy.isHighDopaminePackage(targetPkg)
                val dm = RuntimePolicyStore.currentDayMode(this, now)
                val relaxed = dm.isWeekend || !dm.isBusyWindow
                val dailyGoalReached = NextPrefs.completedFullBlocksToday(this, dayKey) >= policy.dailyTargetSlots
                val entUsedMin = UsageStatsCollector.getTodayTotalEntertainmentSec(this) / 60
                val dailyCapMin = if (dm.isWeekend) policy.threeTier.weekendEntDailyHardCapMin else policy.threeTier.workdayEntDailyHardCapMin
                val winCapMin = MasterSchedulerEngine.windowCumulativeCapMin(dm, dm.minuteOfDay, dailyGoalReached, policy.threeTier)
                val winRemainMin = (minOf(dailyCapMin, winCapMin) - entUsedMin).coerceAtLeast(0)
                subPanel.addView(TextView(this).apply {
                    text = "本时段分仓余 ${winRemainMin}m（上限 ${winCapMin}m）· 银行 ${NextPrefs.breakBankMin(this@EnforcerGateActivity)}/${NextPrefs.BANK_MAX_MIN}m"
                    setTextColor(Color.parseColor("#6B7280")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8))
                })
                if (isHybrid) {
                    if (winRemainMin <= 0) {
                        subPanel.addView(TextView(this).apply {
                            text = "本时段分仓已满 · 下个时段解封"; setTextColor(Color.parseColor("#9A4F2F")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                            gravity = Gravity.CENTER; setPadding(dp(10), dp(9), dp(10), dp(9))
                            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(Color.parseColor("#F6E6DB")) }
                        })
                    } else {
                        if (freeLeft > 0 && !inSameCd) {
                            val freeMin = minOf(policy.threeTier.bufferSinglePassMin, winRemainMin)
                            subPanel.addView(secondaryBtn("领免费 ${freeMin}m 应急（今日剩 ${freeLeft} 次）") {
                                val endMs = TestClock.nowMs(this) + freeMin * 60_000L
                                NextPrefs.incrementBufferPassToday(this, dayKey, targetPkg, endMs)
                                EntertainmentFreezeController.grantSingleAppPass(this, targetPkg, freeMin, policy.threeTier.bufferSameAppCooldownMin) { _, msg ->
                                    runOnUiThread { Toast.makeText(this, "$targetLabel：$msg（免费应急）", Toast.LENGTH_SHORT).show(); launchPackage(targetPkg); finish() }
                                }
                            })
                        }
                        val rawOpts = if (relaxed && !hdPkg) listOf(15, 30) else listOf(5, 10, 15)
                        val opts = rawOpts.filter { it <= winRemainMin }.ifEmpty { listOf(winRemainMin.coerceAtLeast(1)) }
                        opts.forEach { m -> subPanel.addView(secondaryBtn("共享大水库兑 ${m}m") { attemptRedeem(m, 0) }) }
                    }
                    val resMin = policy.hybridResearchMin
                    subPanel.addView(linkBtn("AI 标题判真（相关免费 ${resMin}m）") { runAiGreyRelevanceCheck(resMin) })
                    subPanel.addView(linkBtn("共享屏调研 ${resMin}m") { showHybridResearchDialog(resMin) })
                } else {
                    if (winRemainMin <= 0) {
                        subPanel.addView(TextView(this).apply {
                            text = "本时段分仓已满 · 下个时段解封"; setTextColor(Color.parseColor("#9A4F2F")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                            gravity = Gravity.CENTER; setPadding(dp(10), dp(9), dp(10), dp(9))
                            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(Color.parseColor("#F6E6DB")) }
                        })
                    } else {
                        val rawOpts = if (relaxed && !hdPkg) listOf(15, 35) else listOf(5, 15)
                        val opts = rawOpts.filter { it <= winRemainMin }.distinct().ifEmpty { listOf(winRemainMin.coerceAtLeast(1)) }
                        subPanel.addView(secondaryBtn("用积分兑 ${opts.first()}m") { attemptRedeem(opts.first(), 0) })
                        if (opts.size > 1) subPanel.addView(linkBtn("用积分兑 ${opts[1]}m${if (hdPkg) "（短视频单次≤15m）" else ""}") { attemptRedeem(opts[1], 0) })
                    }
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
            text = "静默离屏 · 规则：连续亮屏/随机静默"
            setTextColor(Color.parseColor("#8E95A4"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            letterSpacing = 0.08f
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
        root.addView(TextView(this).apply {
            text = "临时豁免 30m（退出静默并恢复彩色）"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9BA3B4"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(14), 0, 0)
            setOnClickListener {
                NextPrefs.clearBrick(this@EnforcerGateActivity)
                NextPrefs.setCurfewBypassUntilMs(this@EnforcerGateActivity, System.currentTimeMillis() + 30 * 60_000L)
                GrayscaleDetoxController.setGrayscale(this@EnforcerGateActivity, false, "离屏豁免30m")
                Toast.makeText(this@EnforcerGateActivity, "已解除静默并恢复彩色（豁免 30m）", Toast.LENGTH_SHORT).show()
                finish()
            }
        })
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
            val lbl = UsageStatsCollector.resolveLabel(packageManager, pkg)
            items.add(lbl to { launchPackage(pkg) })
        }
        val fallbackPresets = listOf(
            "Boss直聘" to "com.hpbr.bosszhipin", "Obsidian" to "md.obsidian", "邮箱" to "com.tencent.androidqqmail",
        )
        for ((lbl, pkg) in fallbackPresets) {
            if (items.size >= 4) break
            if (items.none { it.first == lbl }) items.add(lbl to { launchPackage(pkg) })
        }
        items.forEach { (label, action) ->
            val cell = TextView(this).apply {
                text = label; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER; setTextColor(Color.parseColor("#14171F"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, TypedValue.COMPLEX_UNIT_SP)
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
                            matterId = mid, source = "user_note",
                            summary = "切片中断：${reasons[which]}",
                            rawContent = reasons[which],
                            createdMs = System.currentTimeMillis(),
                        ),
                    )
                    if (streak >= 2) { Toast.makeText(this, "连续 2 次中断，主线已标 BLOCKED 建议开 5m Live 拆弹", Toast.LENGTH_LONG).show() }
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
                } else { Toast.makeText(this, "未放行：$why（可花积分续时或回「此刻」）", Toast.LENGTH_LONG).show() }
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
                Toast.makeText(this, "积分不足（需 $fixedGreyCost，当前 $bal/${NextPrefs.BANK_MAX_MIN}）", Toast.LENGTH_LONG).show()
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
        val hdPkg = ProtectedAppPolicy.isHighDopaminePackage(targetPkg)
        val dailyMet = NextPrefs.completedFullBlocksToday(this, NextDb.todayKey(now)) >= RuntimePolicyStore.load(this).dailyTargetSlots
        val quote = RewardRedemptionEngine.quote(
            requestedPassMin = reqMin, currentBankMin = NextPrefs.breakBankMin(this), dayMode = dayMode, policy = policy,
            entTotalTodaySec = UsageStatsCollector.getTodayTotalEntertainmentSec(this),
            globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(this), nowMs = now,
            diaryRequiredPending = diaryPending, dailyQuotaMet = dailyMet,
            isHighDopaminePkg = hdPkg, highDopamineTodaySec = if (hdPkg) UsageStatsCollector.getTodayHighDopamineSec(this, now) else 0,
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

    private fun buildQuickClassifyRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(14))
        }
        val items = listOf("学习白" to "STUDY", "办事免打扰" to "GENTLE", "灰区限时" to "HYBRID", "黑区冻结" to "BLACK")
        items.forEach { (lbl, tier) ->
            row.addView(TextView(this).apply {
                text = lbl; gravity = Gravity.CENTER; setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); paint.isFakeBoldText = true
                setTextColor(Color.parseColor(if (tier == "BLACK") "#FFFFFF" else "#14171F"))
                background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(Color.parseColor(if (tier == "BLACK") "#14171F" else "#EEF1F5")) }
                setPadding(dp(4), dp(9), dp(4), dp(9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = if (tier == "BLACK") 0 else dp(5) }
                setOnClickListener { applyQuickClassify(tier) }
            })
        }
        return row
    }

    private fun applyQuickClassify(tier: String) {
        val p = targetPkg.trim(); if (p.isEmpty()) return
        val study = NextPrefs.studyToolPackages(this).filterNot { it == p }.toMutableList()
        val gentle = NextPrefs.extraSafePackages(this).filterNot { it == p }.toMutableList()
        val hyb = NextPrefs.bufferHybridPackages(this).filterNot { it == p }.toMutableList()
        val blk = NextPrefs.blacklistPackages(this).filterNot { it == p }.toMutableList()
        when (tier) {
            "STUDY" -> study.add(p)
            "GENTLE" -> gentle.add(p)
            "HYBRID" -> hyb.add(p)
            "BLACK" -> blk.add(p)
        }
        NextPrefs.setStudyToolPackages(this, study); NextPrefs.setExtraSafePackages(this, gentle)
        NextPrefs.setBufferHybridPackages(this, hyb); NextPrefs.setBlacklistPackages(this, blk)
        if (tier == "STUDY" || tier == "GENTLE") {
            Toast.makeText(this, "已归类「${targetLabel}」并放行", Toast.LENGTH_SHORT).show()
            launchPackage(p); finish()
        } else if (tier == "BLACK") {
            EntertainmentFreezeController.freezeBlacklist(this, "quick_classify")
            Toast.makeText(this, "已加入黑区冻结：$targetLabel", Toast.LENGTH_SHORT).show()
            goMain("p01")
        } else {
            isUnclassified = false; isHybrid = true
            Toast.makeText(this, "已归为灰区限时：$targetLabel", Toast.LENGTH_SHORT).show()
            setContentView(buildContent())
        }
    }

    private fun buildForcedMeditationView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(26), dp(72), dp(26), dp(42))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#0E1F1A"), Color.parseColor("#162B24")))
        }
        root.addView(TextView(this).apply { text = "沉浸静心 · 闭眼呼吸"; setTextColor(Color.parseColor("#8DB7A9")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); letterSpacing = 0.08f })
        root.addView(TextView(this).apply { text = reasonText; setTextColor(Color.parseColor("#C7DBD3")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(20)) })
        val outerGlow = View(this).apply {
            alpha = 0.55f
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#1E493B")) }
        }
        medOuterGlowView = outerGlow
        val halo = TextView(this).apply {
            gravity = Gravity.CENTER; background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#2A5E4E")); setStroke(dp(8), Color.parseColor("#67A993")) }
        }
        medHaloView = halo
        val stage = android.widget.FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(dp(224), dp(224)) }
        stage.addView(outerGlow, android.widget.FrameLayout.LayoutParams(dp(202), dp(202), Gravity.CENTER))
        stage.addView(halo, android.widget.FrameLayout.LayoutParams(dp(166), dp(166), Gravity.CENTER))
        val phaseTv = TextView(this).apply { text = "吸气 · 4s"; setTextColor(Color.parseColor("#F5F1E9")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f); paint.isFakeBoldText = true; gravity = Gravity.CENTER }
        medPhaseTv = phaseTv
        stage.addView(phaseTv, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        root.addView(stage)
        val clock = TextView(this).apply { text = OffscreenBrickEngine.formatRemainingClock(forcedMedDurSec * 1000L); setTextColor(Color.parseColor("#F5F1E9")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f); paint.isFakeBoldText = true; fontFeatureSettings = "tnum"; setPadding(0, dp(18), 0, dp(10)) }
        medClockTv = clock; root.addView(clock)
        val prog = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000; progress = 0
            progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(
                GradientDrawable().apply { cornerRadius = dp(99).toFloat(); setColor(Color.parseColor("#203931")) },
                android.graphics.drawable.ClipDrawable(GradientDrawable().apply { cornerRadius = dp(99).toFloat(); setColor(Color.parseColor("#67A993")) }, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL),
            ))
            layoutParams = LinearLayout.LayoutParams(dp(180), dp(4)).apply { bottomMargin = dp(20) }
        }
        medProgressBar = prog; root.addView(prog)
        val doneWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT) }
        doneWrap.addView(primaryBtn("趁热开 3m 破冰") {
            val top = NextDb.get(this).listMatters(lane = "MAINLINE").maxByOrNull { it.decayScore }
            MicroBlockService.startOrResume(applicationContext, top?.id, "MAINLINE_SLICE", "3m 破冰：${top?.title ?: "主线"}", top?.boundPkg.orEmpty(), 3, "留 1 行停手书签")
            goMain("p04")
        })
        doneWrap.addView(secondaryBtn("开 Gemini 语音") { Thread { Agent2ApiClient.launchLiveWithModality(applicationContext, "OUTDOOR") }.start(); finish() })
        doneWrap.addView(linkBtn("回到旅途") { goMain("p01") }.apply { setTextColor(Color.parseColor("#A8C9BC")) })
        medDoneWrap = doneWrap; root.addView(doneWrap)
        root.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })
        val emBtn = TextView(this).apply {
            val used = NextPrefs.meditationEmergencyUsed(this@EnforcerGateActivity)
            text = if (used) "本轮 30s 紧急口已用完" else "30s 紧急处理（本轮仅 1 次）"
            isEnabled = !used; gravity = Gravity.CENTER; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor(if (used) "#4A6159" else "#9AB5AA"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener {
                val now = System.currentTimeMillis()
                NextPrefs.setMeditationLock(this@EnforcerGateActivity, NextPrefs.meditationEndsMs(this@EnforcerGateActivity), true, now + 30_000L)
                Toast.makeText(this@EnforcerGateActivity, "30s 紧急处理中，到期自动拉回", Toast.LENGTH_SHORT).show(); finish()
            }
        }
        medEmergencyBtn = emBtn; root.addView(emBtn)
        return root
    }

    private fun tickForcedMeditation() {
        if (medFinished) return
        val now = System.currentTimeMillis()
        val ends = NextPrefs.meditationEndsMs(this).let { if (it > 0L) it else medStartedWallMs + forcedMedDurSec * 1000L }
        val remSec = ((ends - now + 500L) / 1000L).toInt().coerceAtLeast(0)
        medClockTv?.text = OffscreenBrickEngine.formatRemainingClock(remSec * 1000L)
        val totalMs = (medTotalDurSec.coerceAtLeast(1) * 1000L)
        val elapsedMs = (totalMs - (remSec * 1000L)).coerceIn(0L, totalMs)
        medProgressBar?.progress = ((elapsedMs * 1000L) / totalMs).toInt()
        if (remSec <= 0) {
            medFinished = true
            NextPrefs.clearMeditationLock(this)
            medPhaseTv?.text = "已就位"
            medProgressBar?.progress = 1000
            medHaloView?.animate()?.scaleX(1.0f)?.scaleY(1.0f)?.setDuration(500L)?.start()
            medOuterGlowView?.animate()?.scaleX(1.0f)?.scaleY(1.0f)?.setDuration(500L)?.start()
            medDoneWrap?.visibility = View.VISIBLE
            medEmergencyBtn?.visibility = View.GONE
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MeditationCuePlayer.playCue(this, "finish", NextPrefs.meditationSoundEnabled(this), NextPrefs.meditationHapticEnabled(this))
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakGuided(this, "慢慢睁眼，准备起手", true)
            val dm = RuntimePolicyStore.currentDayMode(this)
            val pts = if (DispatchGovernor.isWindDownOrCurfew(dm, now)) 0 else 3
            if (pts > 0) NextPrefs.addBreakBankMin(this, pts)
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VitalityAndEnergyEngine.applyEvent(this, "MEDITATION", now)
            NextDb.get(this).insertFragmentIgnoreDup(FragmentRow("med_${UUID.randomUUID().toString().take(8)}", null, "micro_ping", summary = "[MEDITATION] 静心 ${medTotalDurSec}s", rawContent = "DURATION_MIN:${(medTotalDurSec / 60).coerceAtLeast(1)}\nBANK:+${pts}m", isResolved = true, createdMs = now))
            return
        }
        val elapsed = ((now - medStartedWallMs) / 1000L).toInt().coerceAtLeast(0)
        val slot = elapsed % 12
        val phaseLeft = 4 - (slot % 4)
        val (phase, scale, cue, guide) = when {
            slot < 4 -> listOf("吸气", 1.18f, "inhale", "吸气")
            slot < 8 -> listOf("屏住", 1.18f, "hold", "屏住")
            else -> listOf("慢慢呼", 0.86f, "exhale", "慢慢呼气")
        }
        medPhaseTv?.text = "$phase · ${phaseLeft}s"
        val pk = "${elapsed / 12}_$phase"
        if (pk != medLastPhaseKey) {
            medLastPhaseKey = pk
            val interp = android.view.animation.AccelerateDecelerateInterpolator()
            medHaloView?.animate()?.scaleX(scale as Float)?.scaleY(scale)?.setInterpolator(interp)?.setDuration(3_200L)?.start()
            medOuterGlowView?.animate()?.scaleX((scale as Float) * 1.05f)?.scaleY(scale * 1.05f)?.setInterpolator(interp)?.setDuration(3_500L)?.start()
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MeditationCuePlayer.playCue(this, cue as String, NextPrefs.meditationSoundEnabled(this), NextPrefs.meditationHapticEnabled(this))
            if (elapsed % 24 < 4 || elapsed < 12) io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker.speakGuided(this, guide as String, true)
        }
    }

    private fun setupLightSystemBars() {
        if (isFinishing || isDestroyed) return
        runCatching {
            val w = window ?: return
            val darkMode = mode == MODE_OFFSCREEN_BRICK || mode == MODE_FORCED_MEDITATION || mode == MODE_NIGHT_CURFEW
            @Suppress("DEPRECATION")
            w.statusBarColor = Color.parseColor(when (mode) { MODE_FORCED_MEDITATION -> "#0E1F1A"; MODE_OFFSCREEN_BRICK -> "#15171C"; MODE_NIGHT_CURFEW -> "#182030"; MODE_UNLOCK_SERVE -> "#6C9787"; MODE_HARD_BLOCK -> "#C58C72"; else -> "#8BB8DE" })
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.parseColor(when (mode) { MODE_FORCED_MEDITATION -> "#162B24"; MODE_OFFSCREEN_BRICK -> "#1E222A"; MODE_NIGHT_CURFEW -> "#222C3F"; else -> "#FBF9F6" })
            if (!darkMode) {
                @Suppress("DEPRECATION")
                w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.decorView.post {
                    if (isFinishing || isDestroyed) return@post
                    runCatching {
                        w.insetsController?.let { ic ->
                            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                            ic.setSystemBarsAppearance(if (darkMode) 0 else mask, mask)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val MODE_LIVE_REQUIRED = "LIVE_REQUIRED"; const val MODE_SILENT_FENCE = "SILENT_FENCE"
        const val MODE_HARD_BLOCK = "HARD_BLOCK"; const val MODE_IDLE_ICEBREAKER = "IDLE_ICEBREAKER"
        const val MODE_NIGHT_CURFEW = "NIGHT_CURFEW"; const val MODE_A11Y_REPAIR = "A11Y_REPAIR"
        const val MODE_MICRO_PING = "MICRO_PING"; const val MODE_DIARY_CHECKIN = "DIARY_CHECKIN"
        const val MODE_RANDOM_BOX = "RANDOM_BOX"; const val MODE_OFFSCREEN_BRICK = "OFFSCREEN_BRICK"
        const val MODE_FORCED_MEDITATION = "FORCED_MEDITATION"; const val MODE_UNLOCK_SERVE = "UNLOCK_SERVE"
        const val EXTRA_MODE = "extra_mode"; const val EXTRA_PKG = "extra_pkg"; const val EXTRA_LABEL = "extra_label"
        const val EXTRA_REASON = "extra_reason"; const val EXTRA_MATTER_ID = "extra_matter_id"
        const val EXTRA_IS_HYBRID = "extra_is_hybrid"; const val EXTRA_IS_UNCLASSIFIED = "extra_is_unclassified"
        const val EXTRA_DURATION_SEC = "extra_duration_sec"

        @Volatile var isShowing = false
            private set

        fun launchMode(
            context: Context, mode: String, pkg: String = "", label: String = "", reason: String = "",
            matterId: String = "", isHybrid: Boolean = false, isUnclassified: Boolean = false, durationSec: Int = 90,
        ) {
            val intent = Intent(context, EnforcerGateActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_MODE, mode); putExtra(EXTRA_PKG, pkg); putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_REASON, reason); putExtra(EXTRA_MATTER_ID, matterId); putExtra(EXTRA_IS_HYBRID, isHybrid)
                putExtra(EXTRA_IS_UNCLASSIFIED, isUnclassified); putExtra(EXTRA_DURATION_SEC, durationSec)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
