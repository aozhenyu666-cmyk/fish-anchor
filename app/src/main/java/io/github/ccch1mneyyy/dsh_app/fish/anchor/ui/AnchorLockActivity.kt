package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RandomPulsePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardCheckOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ClipboardVerifier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService

class AnchorLockActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())

    private lateinit var rootFrame: FrameLayout
    private var renderedState: AnchorState? = null
    private var fallbackSubMode: String = "quiz" // "quiz" | "focus"
    private var currentQuestion: OfflineSeedBank.SeedQuestion? = null
    private val seenQuestionIds = LinkedHashSet<String>()
    private var quizFeedbackText: String = ""
    private var quizFeedbackOk: Boolean = true
    private var quizLockButtons: Boolean = false

    // Dynamic views refreshed on 1s ticker
    private var silenceCountdownView: TextView? = null
    private var silenceProgressBar: ProgressBar? = null
    private var statusBannerView: TextView? = null
    private var geminiTextBtn: Button? = null
    private var focusCountdownView: TextView? = null

    // 15-second continuous hold emergency valve state
    private var emergencyHoldStartElapsedMs: Long = 0L
    private var emergencyHoldActive: Boolean = false
    private var emergencyBtnView: TextView? = null
    private var emergencyBarView: ProgressBar? = null

    private val ticker = object : Runnable {
        override fun run() {
            val nowElapsed = SystemClock.elapsedRealtime()
            val cfg = AnchorStore.config(this@AnchorLockActivity)
            val rt = AnchorStore.runtime

            when (rt.state) {
                AnchorState.SILENCE_3M -> {
                    val remMs = (rt.stateEndsElapsedMs - nowElapsed).coerceAtLeast(0L)
                    if (remMs == 0L) {
                        AnchorStore.updateRuntime(this@AnchorLockActivity) {
                            it.copy(state = AnchorState.FLIP_CHOICE, stateEndsElapsedMs = 0L, lastReason = "silence_flipped")
                        }
                        renderForState(animateFlip = true)
                    } else {
                        val remSec = (remMs / 1000L).toInt()
                        silenceCountdownView?.text = "%02d:%02d".format(remSec / 60, remSec % 60)
                        val totalMs = (cfg.silenceDurationSec * 1000L).coerceAtLeast(1L)
                        val pct = (((totalMs - remMs) * 1000L) / totalMs).toInt().coerceIn(0, 1000)
                        silenceProgressBar?.progress = pct
                    }
                }
                AnchorState.FLIP_CHOICE,
                AnchorState.DEFAULT_LOCK,
                AnchorState.GEMINI_TEXT_PASS -> {
                    updateGeminiButtonCooldown(nowElapsed)
                }
                AnchorState.FALLBACK_TASK -> {
                    if (fallbackSubMode == "focus") {
                        val remMs = (rt.fallbackFocusEndsElapsedMs - nowElapsed).coerceAtLeast(0L)
                        if (remMs == 0L && rt.fallbackFocusEndsElapsedMs > 0L) {
                            completeFallbackAndReward()
                            return
                        }
                        val remSec = (remMs / 1000L).toInt()
                        focusCountdownView?.text = "%02d:%02d".format(remSec / 60, remSec % 60)
                    }
                }
                AnchorState.REWARD_PASS,
                AnchorState.EMERGENCY_3M -> {
                    finish()
                    return
                }
                AnchorState.GEMINI_LIVE_WATCH -> Unit
            }
            main.postDelayed(this, 500L)
        }
    }

    private val emergencyHoldTick = object : Runnable {
        override fun run() {
            if (!emergencyHoldActive) return
            val elapsed = (SystemClock.elapsedRealtime() - emergencyHoldStartElapsedMs).coerceAtLeast(0L)
            val pct = ((elapsed * 1000L) / HOLD_EMERGENCY_MS).toInt().coerceIn(0, 1000)
            emergencyBarView?.progress = pct
            val leftSec = (((HOLD_EMERGENCY_MS - elapsed) + 999L) / 1000L).toInt().coerceAtLeast(0)
            if (elapsed >= HOLD_EMERGENCY_MS) {
                emergencyHoldActive = false
                triggerEmergencyPass()
                return
            }
            emergencyBtnView?.text = "按住不松… 还剩 ${leftSec}s 放行应急"
            main.postDelayed(this, 50L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        AnchorStore.init(this)
        AnchorKeeperService.ensureRunning(this)
        rootFrame = FrameLayout(this)
        setContentView(rootFrame)
        renderForState(animateFlip = false)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderForState(animateFlip = false)
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
        main.removeCallbacks(ticker)
        main.post(ticker)
        renderForState(animateFlip = false)
    }

    override fun onPause() {
        AnchorStore.ownUiResumed = false
        cancelEmergencyHold()
        main.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && AnchorStore.shouldAutoCheckClipboardOnReturn()) {
            main.postDelayed({
                if (!isFinishing && AnchorStore.ownUiResumed) {
                    checkClipboardReceipt(manual = false)
                }
            }, 250L)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val st = AnchorStore.runtime.state
        if (st == AnchorState.REWARD_PASS || st == AnchorState.EMERGENCY_3M) {
            super.onBackPressed()
        }
        // Locked states disable Back navigation completely.
    }

    private fun renderForState(animateFlip: Boolean) {
        val rt = AnchorStore.runtime
        if (rt.state == AnchorState.REWARD_PASS || rt.state == AnchorState.EMERGENCY_3M) {
            finish()
            return
        }
        if (rt.state == AnchorState.SILENCE_3M) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (renderedState == rt.state && !animateFlip && rootFrame.childCount > 0) {
            updateGeminiButtonCooldown(SystemClock.elapsedRealtime())
            return
        }
        renderedState = rt.state
        rootFrame.removeAllViews()
        silenceCountdownView = null
        silenceProgressBar = null
        statusBannerView = null
        geminiTextBtn = null
        focusCountdownView = null
        emergencyBtnView = null
        emergencyBarView = null

        val content: View = when (rt.state) {
            AnchorState.SILENCE_3M -> buildSilenceBlackoutView()
            AnchorState.FALLBACK_TASK -> buildFallbackTaskView()
            else -> buildDecisionCardView(rt.state)
        }

        if (animateFlip) {
            content.alpha = 0f
            content.scaleX = 0.96f
            content.scaleY = 0.96f
            rootFrame.addView(content)
            content.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260L).start()
        } else {
            rootFrame.addView(content)
        }
    }

    private fun buildSilenceBlackoutView(): View {
        ClaudeTheme.applyEdgeBars(window, dark = true)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val cfg = AnchorStore.config(this)
        val remSec = AnchorStateMachine.stateRemainingSec(AnchorStore.runtime, SystemClock.elapsedRealtime())

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#141413"))
            setPadding(dp(28), dp(48), dp(28), dp(48))
        }

        box.addView(
            ClaudeTheme.makePillBadge(this, dark = true, label = "变砖静默清脑中", color = ClaudeTheme.terracotta()),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(24)
            },
        )

        val timerTv = TextView(this).apply {
            text = "%02d:%02d".format(remSec / 60, remSec % 60)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 58f)
            typeface = ClaudeTheme.serifDisplayTypeface()
            setTextColor(Color.parseColor("#FAF9F5"))
            gravity = Gravity.CENTER
        }
        silenceCountdownView = timerTv
        box.addView(timerTv)

        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            progressDrawable = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#2B2926"))
            }
            progressTintList = android.content.res.ColorStateList.valueOf(ClaudeTheme.terracotta())
        }
        silenceProgressBar = pb
        box.addView(
            pb,
            LinearLayout.LayoutParams(dp(220), dp(6)).apply {
                topMargin = dp(18)
                bottomMargin = dp(24)
            },
        )

        box.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark = true,
                content = "放下手机深呼吸，先切断冲动与幻想。\n**${cfg.silenceDurationSec / 60} 分钟** 结束后本页原地翻转，零退出路径。",
                sizeSp = 15f,
            ).apply { gravity = Gravity.CENTER },
        )
        return box
    }

    private fun buildDecisionCardView(state: AnchorState): View {
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val cfg = AnchorStore.config(this)
        val day = AnchorStore.todayKey()
        val ledger = AnchorStore.ledger(this)
        val st = ledger.statsFor(day)
        val nowElapsed = SystemClock.elapsedRealtime()
        val blockedPkg = intent?.getStringExtra("blockedPackage").orEmpty().ifBlank { AnchorStore.lastBlockedPackage }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.bgColor(dark))
            isFillViewport = true
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(34), dp(20), dp(28))
        }

        // Top badge row
        val badgeText = when {
            state == AnchorState.FLIP_CHOICE -> "清脑完成 · 选唯一出口"
            state == AnchorState.GEMINI_TEXT_PASS -> "Gemini 10 分钟窗口进行中"
            cfg.pureBrickMode -> "纯变砖模式 · 禁止旁路"
            else -> "底网变砖锁 · 拦截中"
        }
        val badgeColor = if (state == AnchorState.FLIP_CHOICE) ClaudeTheme.terracotta() else ClaudeTheme.inkPrimary(dark)
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(ClaudeTheme.makePillBadge(this, dark, badgeText, badgeColor))
        val activeNonce = AnchorStore.nonces(this).pruned(System.currentTimeMillis()).active.lastOrNull()?.code
        if (!activeNonce.isNullOrBlank()) {
            topRow.addView(
                ClaudeTheme.makePillBadge(this, dark, "CODE: $activeNonce", ClaudeTheme.okGreen()),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(8)
                },
            )
        }
        wrap.addView(topRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        })

        // Target editorial card (with controlled randomness)
        val target = RandomPulsePolicy.pickFlipTarget(
            openFragments = AnchorStore.openFragmentsSorted(this),
            currentNextTask = ledger.currentNextTask,
            passedToday = st.passedCount,
            roll = AnchorStore.flipRollSeed + st.silenceFlipCount + st.lockInterceptCount,
        )
        val heroCard = ClaudeTheme.makeCard(this, dark)
        heroCard.addView(ClaudeTheme.makeMutedText(this, dark, target.badge, 12f).apply {
            setPadding(0, 0, 0, dp(6))
        })
        heroCard.addView(ClaudeTheme.makeDisplayTitle(this, dark, target.title.replace("**", ""), 21f).apply {
            setPadding(0, 0, 0, dp(8))
        })
        heroCard.addView(ClaudeTheme.makeBodyText(this, dark, target.prompt, 14f))
        if (blockedPkg.isNotBlank() && state != AnchorState.FLIP_CHOICE) {
            heroCard.addView(
                ClaudeTheme.makeMutedText(this, dark, "刚拦截：$blockedPkg ｜ 今日过关 ${st.passedCount} 次（+${st.rewardGrantedMin}m）", 12.5f).apply {
                    setPadding(0, dp(10), 0, 0)
                },
            )
        } else {
            heroCard.addView(
                ClaudeTheme.makeMutedText(this, dark, "今日过关 ${st.passedCount} 次（+${st.rewardGrantedMin}m）｜ 空手 ${st.emptyHandedCount} 次 ｜ 救急 ${st.emergencyCount} 次", 12.5f).apply {
                    setPadding(0, dp(10), 0, 0)
                },
            )
        }
        wrap.addView(heroCard)

        // Status banner for receipt errors / cooldown
        val banner = ClaudeTheme.makeBodyText(this, dark, "", 13.5f).apply {
            visibility = View.GONE
            background = ClaudeTheme.softCardDrawable(context, dark, 14)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        statusBannerView = banner
        wrap.addView(banner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // Primary action 1: Gemini Text / Photo (10m)
        val textBtn = ClaudeTheme.makeTerracottaButton(
            this,
            if (state == AnchorState.GEMINI_TEXT_PASS) {
                "回到 Gemini 继续交图 / 拿回执"
            } else {
                "进 Gemini · 文字谋划 / 拍图验货（${cfg.geminiPassDurationMin} 分钟）"
            },
        ).apply {
            setOnClickListener {
                GeminiLauncher.launchTextPass(this@AnchorLockActivity) { ok, _ ->
                    if (ok) finish()
                }
            }
        }
        geminiTextBtn = textBtn
        wrap.addView(textBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Primary action 2: Gemini Live Watch (25m)
        val liveBtn = ClaudeTheme.makeInkButton(this, dark, "启动 Gemini Live · 实时盯梢（${cfg.liveWatchDurationMin} 分钟）").apply {
            setOnClickListener {
                GeminiLauncher.launchLiveWatch(this@AnchorLockActivity) { ok, _ ->
                    if (ok) finish()
                }
            }
        }
        wrap.addView(liveBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Primary action 3: Fixed fallback task (Offline 10 questions or 15m brick focus)
        val fallbackBtn = ClaudeTheme.makeStoneButton(
            this,
            dark,
            "固定保底任务（离线 ${cfg.fallbackQuizRequired} 题 / ${cfg.fallbackFocusMin} 分钟纯砖专注）",
        ).apply {
            setOnClickListener {
                AnchorStore.updateRuntime(this@AnchorLockActivity) { rt ->
                    AnchorStateMachine.enterFallbackTask(rt, SystemClock.elapsedRealtime(), cfg)
                }
                currentQuestion = null
                seenQuestionIds.clear()
                quizFeedbackText = ""
                renderForState(animateFlip = false)
            }
        }
        wrap.addView(fallbackBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Manual clipboard receipt verification
        val pasteBtn = ClaudeTheme.makeStoneButton(this, dark, "📋 粘贴核验回执【DFY_PASS】").apply {
            setOnClickListener {
                checkClipboardReceipt(manual = true)
            }
        }
        wrap.addView(pasteBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(16)
        })

        // Quiet 15-second continuous hold emergency valve in corner/bottom
        val emWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(4))
        }
        val emBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(ClaudeTheme.errRed())
        }
        emergencyBarView = emBar
        emWrap.addView(emBar, LinearLayout.LayoutParams(dp(180), dp(4)).apply { bottomMargin = dp(6) })

        val emBtn = TextView(this).apply {
            text = "🆘 真遇急事？长按 15 秒不松手临时放行 ${cfg.emergencyDurationMin} 分钟（记入账本）"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = ClaudeTheme.thickBodyTypeface()
            setTextColor(ClaudeTheme.inkMuted(dark))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startEmergencyHold()
                        true
                    }
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        cancelEmergencyHold()
                        true
                    }
                    else -> false
                }
            }
        }
        emergencyBtnView = emBtn
        emWrap.addView(emBtn)
        wrap.addView(emWrap)

        // Subtle settings entry ONLY when not in FLIP_CHOICE and not pureBrickMode
        if (state == AnchorState.DEFAULT_LOCK && !cfg.pureBrickMode) {
            wrap.addView(TextView(this).apply {
                text = "打开「语锚·静默」规则台"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = ClaudeTheme.thickTitleTypeface()
                setTextColor(ClaudeTheme.inkMuted(dark))
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setOnClickListener {
                    startActivity(Intent(this@AnchorLockActivity, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                }
            })
        }

        scroll.addView(wrap)
        updateGeminiButtonCooldown(nowElapsed)
        return scroll
    }

    private fun buildFallbackTaskView(): View {
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val cfg = AnchorStore.config(this)
        val rt = AnchorStore.runtime

        val scroll = ScrollView(this).apply {
            setBackgroundColor(ClaudeTheme.bgColor(dark))
            isFillViewport = true
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(34), dp(20), dp(28))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(ClaudeTheme.makePillBadge(this, dark, "固定保底任务", ClaudeTheme.terracotta()))
        headerRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "返回选择页").apply {
                setOnClickListener {
                    AnchorStore.updateRuntime(this@AnchorLockActivity) {
                        it.copy(state = AnchorState.FLIP_CHOICE, fallbackFocusEndsElapsedMs = 0L)
                    }
                    renderForState(animateFlip = false)
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(10)
            },
        )
        wrap.addView(headerRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // Mode switcher: Quiz vs 15m brick focus
        val switchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val quizTab = if (fallbackSubMode == "quiz") {
            ClaudeTheme.makeInkButton(this, dark, "离线 ${cfg.fallbackQuizRequired} 题冲关")
        } else {
            ClaudeTheme.makeStoneButton(this, dark, "离线 ${cfg.fallbackQuizRequired} 题冲关")
        }.apply {
            setOnClickListener {
                fallbackSubMode = "quiz"
                renderedState = null
                renderForState(animateFlip = false)
            }
        }
        val focusTab = if (fallbackSubMode == "focus") {
            ClaudeTheme.makeInkButton(this, dark, "${cfg.fallbackFocusMin} 分钟纯砖计时")
        } else {
            ClaudeTheme.makeStoneButton(this, dark, "${cfg.fallbackFocusMin} 分钟纯砖计时")
        }.apply {
            setOnClickListener {
                fallbackSubMode = "focus"
                renderedState = null
                renderForState(animateFlip = false)
            }
        }
        switchRow.addView(quizTab, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        switchRow.addView(focusTab, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        wrap.addView(switchRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        })

        if (fallbackSubMode == "focus") {
            val card = ClaudeTheme.makeCard(this, dark)
            val remSec = ((rt.fallbackFocusEndsElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
            card.addView(ClaudeTheme.makeMutedText(this, dark, "线下做题 / 看书 / 办事期间保持纯砖锁定"))
            val tv = TextView(this).apply {
                text = "%02d:%02d".format(remSec / 60, remSec % 60)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
                typeface = ClaudeTheme.serifDisplayTypeface()
                setTextColor(ClaudeTheme.inkPrimary(dark))
                gravity = Gravity.CENTER
                setPadding(0, dp(18), 0, dp(18))
            }
            focusCountdownView = tv
            card.addView(tv)
            card.addView(ClaudeTheme.makeBodyText(this, dark, "倒计时满自动解冻 Gemini 冷却并奖励 **${cfg.fallbackRewardMin} 分钟** 合法放行。"))
            wrap.addView(card)
        } else {
            val q = currentQuestion ?: OfflineSeedBank.pickNext(seenQuestionIds, AnchorStore.flipRollSeed).also {
                currentQuestion = it
            }
            val card = ClaudeTheme.makeCard(this, dark)
            card.addView(ClaudeTheme.makeMutedText(this, dark, "${q.topic} ｜ 进度：${rt.fallbackSolvedCount} / ${cfg.fallbackQuizRequired} 题", 12.5f).apply {
                setPadding(0, 0, 0, dp(8))
            })
            card.addView(ClaudeTheme.makeDisplayTitle(this, dark, q.stem, 18f).apply {
                setPadding(0, 0, 0, dp(14))
            })
            val letters = listOf("A", "B", "C", "D")
            q.options.forEachIndexed { idx, opt ->
                val letter = letters.getOrElse(idx) { "A" }
                val optBtn = ClaudeTheme.makeStoneButton(this, dark, "$letter. $opt").apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    isEnabled = !quizLockButtons
                    setOnClickListener {
                        if (quizLockButtons) return@setOnClickListener
                        quizLockButtons = true
                        val grade = OfflineSeedBank.grade(q.id, letter)
                        seenQuestionIds.add(q.id)
                        if (grade.correct) {
                            val nextSolved = AnchorStore.runtime.fallbackSolvedCount + 1
                            AnchorStore.updateRuntime(this@AnchorLockActivity) { cur ->
                                cur.copy(fallbackSolvedCount = nextSolved)
                            }
                            quizFeedbackOk = true
                            quizFeedbackText = "✓ 回答正确！${grade.analysis}"
                            if (nextSolved >= cfg.fallbackQuizRequired) {
                                main.postDelayed({ completeFallbackAndReward() }, 650L)
                                renderedState = null
                                renderForState(animateFlip = false)
                                return@setOnClickListener
                            }
                        } else {
                            quizFeedbackOk = false
                            quizFeedbackText = "✗ 正确答案是 ${grade.expectedAnswer}。${grade.analysis}"
                        }
                        renderedState = null
                        renderForState(animateFlip = false)
                        main.postDelayed({
                            quizLockButtons = false
                            currentQuestion = OfflineSeedBank.pickNext(seenQuestionIds, AnchorStore.flipRollSeed)
                            renderedState = null
                            renderForState(animateFlip = false)
                        }, 1_100L)
                    }
                }
                card.addView(optBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                })
            }
            if (quizFeedbackText.isNotBlank()) {
                card.addView(
                    ClaudeTheme.makeBodyText(this, dark, quizFeedbackText, 13.5f).apply {
                        setTextColor(if (quizFeedbackOk) ClaudeTheme.okGreen() else ClaudeTheme.errRed())
                        setPadding(0, dp(8), 0, 0)
                    },
                )
            }
            wrap.addView(card)
        }

        scroll.addView(wrap)
        return scroll
    }

    private fun completeFallbackAndReward() {
        val cfg = AnchorStore.config(this)
        val day = AnchorStore.todayKey()
        val nowElapsed = SystemClock.elapsedRealtime()
        AnchorStore.updateLedger(this) { it.recordFallbackCompleted(day, cfg.fallbackRewardMin) }
        AnchorStore.updateRuntime(this) { rt -> AnchorStateMachine.completeFallbackSuccess(rt, nowElapsed, cfg) }
        Toast.makeText(this, "保底任务达标！Gemini 已解冻并奖励 ${cfg.fallbackRewardMin} 分钟", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun updateGeminiButtonCooldown(nowElapsed: Long) {
        val btn = geminiTextBtn ?: return
        val rt = AnchorStore.runtime
        val cfg = AnchorStore.config(this)
        if (AnchorStateMachine.isGeminiInCooldown(rt, nowElapsed)) {
            val remSec = AnchorStateMachine.geminiCooldownRemainingSec(rt, nowElapsed)
            btn.isEnabled = false
            btn.alpha = 0.55f
            btn.text = "Gemini 冷却中（剩余 %02d:%02d）· 请先做保底任务".format(remSec / 60, remSec % 60)
        } else {
            btn.isEnabled = true
            btn.alpha = 1f
            btn.text = if (rt.state == AnchorState.GEMINI_TEXT_PASS) {
                val leftSec = AnchorStateMachine.stateRemainingSec(rt, nowElapsed)
                "回到 Gemini 交图/拿回执（剩余 %02d:%02d）".format(leftSec / 60, leftSec % 60)
            } else {
                "进 Gemini · 文字谋划 / 拍图验货（${cfg.geminiPassDurationMin} 分钟）"
            }
        }
    }

    private fun startEmergencyHold() {
        if (emergencyHoldActive) return
        emergencyHoldActive = true
        emergencyHoldStartElapsedMs = SystemClock.elapsedRealtime()
        main.removeCallbacks(emergencyHoldTick)
        main.post(emergencyHoldTick)
    }

    private fun cancelEmergencyHold() {
        if (!emergencyHoldActive) return
        emergencyHoldActive = false
        main.removeCallbacks(emergencyHoldTick)
        emergencyBarView?.progress = 0
        val cfg = AnchorStore.config(this)
        emergencyBtnView?.text = "🆘 真遇急事？长按 15 秒不松手临时放行 ${cfg.emergencyDurationMin} 分钟（记入账本）"
    }

    private fun triggerEmergencyPass() {
        val cfg = AnchorStore.config(this)
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val day = AnchorStore.todayKey(nowWall)
        AnchorStore.updateLedger(this) {
            it.recordEmergency(nowWall, day, cfg.emergencyDurationMin, "锁屏角落长按 15s 紧急救急")
        }
        AnchorStore.updateRuntime(this) { rt ->
            AnchorStateMachine.enterEmergency3m(rt, nowElapsed, cfg)
        }
        Toast.makeText(this, "已临时放行 ${cfg.emergencyDurationMin} 分钟并记入账本", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun checkClipboardReceipt(manual: Boolean) {
        when (val outcome = ClipboardVerifier.checkAndApply(this, manual)) {
            ClipboardCheckOutcome.Skipped -> Unit
            is ClipboardCheckOutcome.Error -> showBanner(outcome.message, isError = true)
            is ClipboardCheckOutcome.Success -> {
                Toast.makeText(this, outcome.message, Toast.LENGTH_LONG).show()
                if (outcome.shouldFinishLockScreen) {
                    finish()
                } else {
                    showBanner(outcome.message, isError = false)
                    renderForState(animateFlip = false)
                }
            }
        }
    }

    private fun showBanner(msg: String, isError: Boolean) {
        val tv = statusBannerView ?: return
        val dark = ClaudeTheme.isDark(this)
        tv.visibility = View.VISIBLE
        tv.text = msg
        tv.setTextColor(if (isError) ClaudeTheme.errRed() else ClaudeTheme.okGreen())
        if (!dark && isError) {
            tv.setBackgroundColor(Color.parseColor("#FDF2F2"))
        }
    }

    companion object {
        private const val HOLD_EMERGENCY_MS = 15_000L
    }
}
