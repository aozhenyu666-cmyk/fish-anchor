package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AntiFluffValidator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TailscaleBridgeClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoVoiceSpeaker

/**
 * Dedicated Immersive Focus-Lock Screen (伴侣+黑名单压制专注锁机台):
 * - Keeps screen awake cleanly with soft eye-protection palettes (zero Accessibility/Device Owner).
 * - Displays live MM:SS countdown, elapsed focus telemetry, 10m checkpoint status, and live TTS coach.
 * - Allows constitutional whitelisted Gemini Live jump without penalty; gates early breakouts behind anti-fluff + -5m bank penalty.
 */
class FocusLockActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var appliedThemeSig = ""
    private var authorizedExit = false
    private var completedSettled = false
    private var earlySubmitAttempts = 0
    private var breakoutAttempts = 0

    private var lockStartWallMs = 0L
    private var lockDurMin = 15
    private var lockGoal = "专注推进"
    private var verdictScript = ""
    private var customTaskId = ""

    private lateinit var statusPillTv: TextView
    private lateinit var chronoDial: ChronoArcDialView
    private lateinit var subStatsTv: TextView
    private lateinit var activePanel: LinearLayout
    private lateinit var donePanel: LinearLayout
    private lateinit var doneSummaryTv: TextView
    private lateinit var voiceToggleChip: TextView

    private val ticker = object : Runnable {
        override fun run() {
            updateCountdownUi()
            main.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyLightStatusBar(this, "#F5F6F8", true)

        handleStartOrResumeIntent(intent)
        buildContent(dark)
        updateCountdownUi()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleStartOrResumeIntent(intent)
        updateCountdownUi()
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.dismissCapsule()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
            return
        }
        main.removeCallbacks(ticker)
        main.post(ticker)
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.showOrUpdateCapsule(this)
        main.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val now = System.currentTimeMillis()
        if (!authorizedExit && !completedSettled && !isFinishing && YumaoPrefs.microBlockEndWallMs(this) > now) {
            val elapsedSec = ((now - lockStartWallMs) / 1000L).toInt().coerceAtLeast(1)
            YumaoDb.get(this).logDispatchEvent(
                channel = "focus_lock",
                target = "${lockDurMin}m · $lockGoal",
                outcome = DispatchOutcome.ESCAPED,
                durationSec = elapsedSec,
                verdictText = "锁机期间切出应用",
            )
            val lockIntent = Intent(this, FocusLockActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            RefreezeAlarmReceiver.postPopupNotification(
                this,
                "专注锁机仍在计时 · ${lockGoal.take(18)}",
                "不要切去刷信息流，点此直接回到锁机台完成倒计时。",
                lockIntent,
            )
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (completedSettled || YumaoPrefs.microBlockEndWallMs(this) <= System.currentTimeMillis()) {
            authorizedExit = true
            finish()
            return
        }
        showBreakoutPenaltySheet()
    }

    private fun handleStartOrResumeIntent(src: Intent?) {
        val now = System.currentTimeMillis()
        val reqDur = src?.getIntExtra(EXTRA_START_DURATION_MIN, 0) ?: 0
        val reqGoal = src?.getStringExtra(EXTRA_GOAL_LABEL).orEmpty().trim()
        val reqVerdict = src?.getStringExtra(EXTRA_VERDICT_SCRIPT).orEmpty().trim()
        val autoFreeze = src?.getBooleanExtra(EXTRA_AUTO_FREEZE, true) ?: true
        val reqCustomId = src?.getStringExtra(EXTRA_CUSTOM_TASK_ID).orEmpty().trim()
        if (reqCustomId.isNotEmpty()) {
            customTaskId = reqCustomId
        }

        val existingEnd = YumaoPrefs.microBlockEndWallMs(this)
        if (existingEnd > now) {
            lockDurMin = YumaoPrefs.microBlockDurationMin(this).coerceIn(5, 60)
            lockGoal = YumaoPrefs.microBlockLabel(this).ifBlank { reqGoal.ifBlank { "专注锁机" } }
            lockStartWallMs = existingEnd - lockDurMin * 60_000L
        } else if (reqDur > 0) {
            lockDurMin = reqDur.coerceIn(5, 60)
            val camp = YumaoDb.get(this).activeCampaign()
            lockGoal = reqGoal.ifBlank {
                camp.tomorrowFirstStep.ifBlank { camp.task3dTitle }.ifBlank { "${lockDurMin}m 专注锁机" }
            }.take(48)
            val (verifiedToday, _, _) = YumaoDb.get(this).countTodayVerificationUnits()
            val ckInterval = DefensiveVerificationEngine.nextCheckpointIntervalMin(
                verifiedToday,
                YumaoPrefs.defensiveLockPolicy(this),
            )
            val (_, endWall) = MicroBlockService.startOrResume(this, lockDurMin, lockGoal, checkpointIntervalMin = ckInterval)
            lockStartWallMs = endWall - lockDurMin * 60_000L

            val sliceId = YumaoPrefs.activeFocusSliceId(this).ifBlank { "lock_${now.toString(36)}" }
            val issued = ChallengeTaintEngine.issueChallengeCode(sliceId, lockGoal, now)
            YumaoPrefs.setActiveChallengeState(this, issued)
            YumaoPrefs.clearEscalationState(this, now)
            RefreezeAlarmReceiver.cancelEscalationTick(this)

            verdictScript = reqVerdict.ifBlank {
                "已进入${lockDurMin}分钟专注锁机，目标$lockGoal。请放下无关软件，做完这局再领放风。"
            }
            YumaoDb.get(this).logDispatchEvent(
                channel = "focus_lock",
                target = "${lockDurMin}m · $lockGoal",
                outcome = DispatchOutcome.LOCKED_IN,
                verdictText = verdictScript,
            )
            if (autoFreeze && YumaoPrefs.shizukuFreezeEnabled(this)) {
                EntertainmentFreezeController.freezeBlacklist(this, "focus_lock_start") { ok, _ ->
                    main.post {
                        if (!isFinishing && ::statusPillTv.isInitialized) {
                            statusPillTv.text = if (ok) {
                                "专注锁机守卫中 · 娱乐黑名单已压制"
                            } else {
                                "伴侣专注锁机中（无障碍守卫）"
                            }
                        }
                    }
                }
            }
            YumaoVoiceSpeaker.speak(this, verdictScript)
        } else {
            val camp = YumaoDb.get(this).activeCampaign()
            lockDurMin = 15
            lockGoal = camp.tomorrowFirstStep.ifBlank { camp.task3dTitle }.ifBlank { "15m 破冰锁机" }
            val (_, endWall) = MicroBlockService.startOrResume(this, lockDurMin, lockGoal, checkpointIntervalMin = 0)
            lockStartWallMs = endWall - lockDurMin * 60_000L
            val issued = ChallengeTaintEngine.issueChallengeCode(YumaoPrefs.activeFocusSliceId(this).ifBlank { "lock_${now.toString(36)}" }, lockGoal, now)
            YumaoPrefs.setActiveChallengeState(this, issued)
            YumaoPrefs.clearEscalationState(this, now)
            RefreezeAlarmReceiver.cancelEscalationTick(this)
            verdictScript = "已启动15分钟专注锁机，目标$lockGoal。"
            YumaoDb.get(this).logDispatchEvent(
                channel = "focus_lock",
                target = "15m · $lockGoal",
                outcome = DispatchOutcome.LOCKED_IN,
                verdictText = verdictScript,
            )
            YumaoVoiceSpeaker.speak(this, verdictScript)
        }

        if (verdictScript.isBlank()) {
            verdictScript = reqVerdict.ifBlank { "当前正在执行「$lockGoal」，保持节奏不要分心。" }
        }
    }

    private fun buildContent(dark: Boolean) {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val root = ScrollView(this).apply {
            background = ClaudeTheme.canvasGradientDrawable()
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val profLabel = YumaoPrefs.activeWorkProfile(this).label
        val dayPhase = GeminiLiveProbe.resolveCurrentDayPhase(this)
        statusPillTv = ClaudeTheme.makePillBadge(
            this,
            false,
            "${dayPhase.shortTag} · $profLabel",
            ClaudeTheme.signalAccent(),
        )
        topBar.addView(statusPillTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        voiceToggleChip = ClaudeTheme.makeGhostChip(
            this,
            false,
            if (YumaoPrefs.voiceBroadcastEnabled(this)) "语音开" else "已静音",
        ) {
            val next = !YumaoPrefs.voiceBroadcastEnabled(this)
            YumaoPrefs.setVoiceBroadcastEnabled(this, next)
            voiceToggleChip.text = if (next) "语音开" else "已静音"
            if (next) {
                YumaoVoiceSpeaker.speak(this, verdictScript, forceEvenIfQuiet = true)
            } else {
                YumaoVoiceSpeaker.stop()
            }
        }
        topBar.addView(voiceToggleChip)
        wrap.addView(
            topBar,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(14) },
        )

        val heroCard = ClaudeTheme.makePorcelainCard(this, tintedMist = true, topAccentColor = ClaudeTheme.sapphire())
        val lockHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        lockHeaderRow.addView(ClaudeTheme.makeCeramicIconWell(this, R.drawable.ic_v10_lock, ClaudeTheme.sapphire()), LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) })
        lockHeaderRow.addView(ClaudeTheme.makeEyebrow(this, false, "ACTIVE FOCUS LOCK · 白名单已收窄：$profLabel"))
        heroCard.addView(lockHeaderRow)
        heroCard.addView(
            ClaudeTheme.makeDisplayTitle(this, false, lockGoal, 20f).apply {
                setPadding(0, dp(8), 0, dp(10))
            },
        )

        chronoDial = ChronoArcDialView(this)
        heroCard.addView(
            chronoDial,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(4)
                bottomMargin = dp(8)
            },
        )

        subStatsTv = ClaudeTheme.makeMutedText(this, false, "已专注 0m · 完工奖 +5m 放风", 12.5f).apply {
            typeface = ClaudeTheme.monoBoldTypeface()
            gravity = Gravity.CENTER
        }
        heroCard.addView(subStatsTv)

        val verdictCard = ClaudeTheme.makeBodyText(this, false, "裁决指令：$verdictScript", 13.5f).apply {
            background = ClaudeTheme.softCardDrawable(this@FocusLockActivity, false, 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener {
                YumaoVoiceSpeaker.speak(this@FocusLockActivity, verdictScript, forceEvenIfQuiet = true)
            }
        }
        heroCard.addView(
            verdictCard,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(12) },
        )
        wrap.addView(heroCard)

        // Active Controls Panel
        activePanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Study Whitelist Exclusive Quick Dock (Safe launch during lock without escape penalty)
        val wlCard = ClaudeTheme.makePorcelainCard(this)
        wlCard.addView(ClaudeTheme.makeEyebrow(this, false, "锁机专用安全直达区").apply { setPadding(0, 0, 0, dp(6)) })
        wlCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "一键唤起随行视界 / Gemini Live（免罚）").apply {
                setOnClickListener {
                    authorizedExit = true
                    YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                    val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(this@FocusLockActivity)
                    Toast.makeText(this@FocusLockActivity, "$msg（锁机计时仍在后台运行）", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )

        val pm = packageManager
        val studyPkgs = YumaoPrefs.studyToolPackages(this).mapNotNull { pkg ->
            val launch = pm.getLaunchIntentForPackage(pkg) ?: return@mapNotNull null
            val lbl = runCatching {
                val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                else @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
            Triple(pkg, lbl, launch)
        }.take(6)

        if (studyPkgs.isNotEmpty() || TailscaleBridgeProtocol.normalizeHost(YumaoPrefs.tailscaleBridgeConfig(this).host).isNotEmpty()) {
            val dockRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val dockRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val dockEntries = ArrayList<Pair<String, () -> Unit>>()
            studyPkgs.forEach { (_, lbl, launchIntent) ->
                dockEntries.add(
                    lbl.take(8) to {
                        authorizedExit = true
                        YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { startActivity(launchIntent) }
                        Toast.makeText(this@FocusLockActivity, "已免罚切入白名单：$lbl", Toast.LENGTH_SHORT).show()
                    },
                )
            }
            if (TailscaleBridgeProtocol.normalizeHost(YumaoPrefs.tailscaleBridgeConfig(this).host).isNotEmpty()) {
                dockEntries.add(
                    "DeepTutor" to {
                        authorizedExit = true
                        YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                        val (_, m) = TailscaleBridgeClient.openDeepTutorInBrowser(this@FocusLockActivity)
                        Toast.makeText(this@FocusLockActivity, m, Toast.LENGTH_SHORT).show()
                    },
                )
            }
            dockEntries.forEachIndexed { idx, (lbl, act) ->
                val targetRow = if (idx < 3) dockRow1 else dockRow2
                val chip = ClaudeTheme.makeGhostChip(this, false, lbl) { act() }
                targetRow.addView(
                    chip,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx % 3 < 2) marginEnd = dp(6)
                    },
                )
            }
            if (dockRow1.childCount > 0) {
                wlCard.addView(dockRow1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
            }
            if (dockRow2.childCount > 0) {
                wlCard.addView(dockRow2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
            }
        }
        activePanel.addView(wlCard)

        val proofRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        proofRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "交 10m 极简验收").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    authorizedExit = true
                    YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                    startActivity(
                        Intent(this@FocusLockActivity, VerificationSubmitActivity::class.java).apply {
                            putExtra(VerificationSubmitActivity.EXTRA_PREFILL_NOTE, lockGoal)
                            putExtra(VerificationSubmitActivity.EXTRA_TARGET_STAR_ID, YumaoPrefs.activeFocusSliceStarNodeId(this@FocusLockActivity))
                        },
                    )
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(8) },
        )
        proofRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "刚需限时 (3-5m)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setOnClickListener {
                    MicroPassSheetHelper.showDialog(this@FocusLockActivity) {
                        authorizedExit = true
                        YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f),
        )
        activePanel.addView(
            proofRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )

        val actRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "提前完工交卷").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setOnClickListener { showEarlyFinishSheet() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        actRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "申请破锁 (-5m)").apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(ClaudeTheme.errRed())
                setOnClickListener { showBreakoutPenaltySheet() }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        activePanel.addView(actRow)
        wrap.addView(activePanel)

        // Completion Panel (shown when countdown finishes or early deliverable accepted)
        donePanel = ClaudeTheme.makePorcelainCard(this, tintedMist = true).apply { visibility = View.GONE }
        donePanel.addView(ClaudeTheme.makeSectionTitle(this, false, "本轮锁机验收通过 · 已自动勾销切片"))
        doneSummaryTv = ClaudeTheme.makeBodyText(this, false, "", 14f).apply {
            setPadding(0, 0, 0, dp(12))
        }
        donePanel.addView(doneSummaryTv)
        donePanel.addView(
            ClaudeTheme.makeTerracottaButton(this, "1键抓近20m截图 + 挑战码直投 Gemini").apply {
                setOnClickListener {
                    authorizedExit = true
                    YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                    val (_, msg) = GeminiLiveProbe.dispatchToGeminiViaRouter(
                        this@FocusLockActivity,
                        ContextRouterKind.VERIFY_15M,
                        attachLatestScreenshot = true,
                        extraNote = "刚完成专注切片：$lockGoal",
                    )
                    Toast.makeText(this@FocusLockActivity, msg, Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )
        donePanel.addView(
            ClaudeTheme.makeStoneButton(this, false, "立即进下一棒接力（零真空续跑 / 看课 / 找 Gemini）").apply {
                setOnClickListener {
                    authorizedExit = true
                    val label = lockGoal
                    finish()
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard.showNextStepRelayOverlay(
                        this@FocusLockActivity,
                        completedLabel = label,
                        rewardMin = 0,
                    )
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )
        donePanel.addView(
            ClaudeTheme.makeStoneButton(this, false, "交 10m 硬验收（带入本切片 & 点亮星图）").apply {
                setOnClickListener {
                    authorizedExit = true
                    startActivity(
                        Intent(this@FocusLockActivity, VerificationSubmitActivity::class.java).apply {
                            putExtra(VerificationSubmitActivity.EXTRA_PREFILL_NOTE, lockGoal)
                            putExtra(VerificationSubmitActivity.EXTRA_TARGET_STAR_ID, YumaoPrefs.activeFocusSliceStarNodeId(this@FocusLockActivity))
                        },
                    )
                    finish()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) },
        )
        val doneRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        doneRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "再连开 20m").apply {
                setOnClickListener {
                    completedSettled = false
                    donePanel.visibility = View.GONE
                    activePanel.visibility = View.VISIBLE
                    handleStartOrResumeIntent(
                        Intent().apply {
                            putExtra(EXTRA_START_DURATION_MIN, 20)
                            putExtra(EXTRA_GOAL_LABEL, lockGoal)
                            putExtra(EXTRA_VERDICT_SCRIPT, "顺着当前手感再锁机20分钟，不要断开。")
                        },
                    )
                    updateCountdownUi()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        doneRow.addView(
            ClaudeTheme.makeStoneButton(this, dark, "返回主控台").apply {
                setOnClickListener {
                    authorizedExit = true
                    YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                    finish()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        donePanel.addView(doneRow)
        wrap.addView(donePanel)

        root.addView(wrap)
        setContentView(root)
    }

    private fun updateCountdownUi() {
        if (completedSettled) return
        val now = System.currentTimeMillis()
        val endWall = YumaoPrefs.microBlockEndWallMs(this)
        if (endWall <= 0L) {
            onCountdownCompleted()
            return
        }
        val remMs = (endWall - now).coerceAtLeast(0L)
        if (remMs == 0L) {
            onCountdownCompleted()
            return
        }
        val remSec = (remMs / 1000L).toInt()
        val totalSec = (lockDurMin * 60).coerceAtLeast(60)
        val elapsedSec = (totalSec - remSec).coerceAtLeast(0)
        val frac = (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0.03f, 1f)
        val ch = YumaoPrefs.activeChallengeState(this)
        val codeStr = if (ch != null) "${ch.code} · ${ch.status.label.take(2)}" else "${lockDurMin}m 局"
        chronoDial.setState(
            timeDisplay = "%02d:%02d".format(remSec / 60, remSec % 60),
            fraction = frac,
            codeText = codeStr,
            status = ch?.status ?: ChallengeCodeStatus.CLEAN,
            caption = "进行中",
            animate = false,
        )

        val expectedReward = if (lockDurMin >= 40) BreakBankPolicy.REWARD_SESSION_45_MIN else BreakBankPolicy.REWARD_MICRO_15_20_MIN
        val ckDone = YumaoPrefs.sessionCheckpointsDone(this)
        val ckStr = if (YumaoPrefs.sessionCheckpointIntervalMin(this) > 0) " · 打点已完成 $ckDone 次" else ""
        val taintWarn = if (ch?.status == ChallengeCodeStatus.TAINTED) " · 挑战码已污染" else ""
        subStatsTv.text = "已专注 ${elapsedSec / 60}m · 完工奖 +${expectedReward}m$ckStr$taintWarn"
    }

    private fun onCountdownCompleted() {
        var awardedMin = 0
        var newBalance = YumaoPrefs.breakBankBalanceMin(this)
        synchronized(SETTLE_LOCK) {
            if (completedSettled) return
            completedSettled = true
            val wasActive = YumaoPrefs.microBlockEndWallMs(this) > 0L
            val reward = if (lockDurMin >= 40) BreakBankPolicy.REWARD_SESSION_45_MIN else BreakBankPolicy.REWARD_MICRO_15_20_MIN
            MicroBlockService.stop(this)
            if (wasActive) {
                awardedMin = reward
                newBalance = YumaoPrefs.addBreakBankMinutes(this, reward)
                val db = YumaoDb.get(this)
                db.logDispatchEvent(
                    channel = "focus_lock",
                    target = "${lockDurMin}m · $lockGoal",
                    outcome = DispatchOutcome.COMPLETED,
                    durationSec = lockDurMin * 60,
                    bankDeltaMin = reward,
                    verdictText = "锁机倒计时完工",
                )
                db.saveMemory(
                    kind = "micro_block",
                    title = "锁机完工：$lockGoal (${lockDurMin}m | +${reward}m)",
                    content = "严格完成 ${lockDurMin}m 锁机，放风余额增至 ${newBalance}m。",
                )
                if (customTaskId.isNotBlank()) {
                    db.markCustomTaskCompletedToday(customTaskId)
                }
                val sliceId = YumaoPrefs.activeFocusSliceId(this)
                if (sliceId.isNotBlank()) {
                    db.markPlanSliceDone(sliceId, true)
                    YumaoPrefs.setActiveFocusSliceId(this, "")
                }
                RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(this)
                YumaoVoiceSpeaker.speak(this, "恭喜，${lockDurMin}分钟专注锁机全部完成！放风金库入账${reward}分钟。")
            }
        }
        val ch = YumaoPrefs.activeChallengeState(this)
        chronoDial.setState(
            timeDisplay = "00:00",
            fraction = 1f,
            codeText = ch?.code ?: "已完成",
            status = ch?.status ?: ChallengeCodeStatus.CLEAN,
            caption = "完工待交图",
            animate = true,
        )
        activePanel.visibility = View.GONE
        donePanel.visibility = View.VISIBLE
        doneSummaryTv.text = if (awardedMin > 0) {
            "本轮「$lockGoal」已稳稳守住 ${lockDurMin}m，奖励 +${awardedMin}m 放风存款（当前余额 ${newBalance}m）。"
        } else {
            "本轮「$lockGoal」已交由后台闹钟完成结算，当前放风存款余额 ${newBalance}m。"
        }
    }

    private fun showEarlyFinishSheet() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val elapsedMin = (((System.currentTimeMillis() - lockStartWallMs).coerceAtLeast(0L)) / 60_000L).toInt()
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "提前完工交卷（已锁 ${elapsedMin}m）",
            subtitle = "禁剪贴板粘贴（支持手打或豆包语音），写明真实产出物",
        ) { col, dialog ->
            val et = ClaudeTheme.makeNoPasteEditText(this, dark, "例：已写完资料分析P14第1-8题并对完错因").apply {
                minLines = 2
            }
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "提交成果并结算").apply {
                    setOnClickListener {
                        val raw = et.text.toString().trim()
                        val check = AntiFluffValidator.validate(raw, minChars = 10, requireConcreteFact = false)
                        if (!check.passed) {
                            earlySubmitAttempts += 1
                            val (allowPass, msg) = AntiFluffValidator.friendlyAntiDeadlockGuidance(
                                baseReason = check.reason,
                                attemptRound = earlySubmitAttempts,
                                fallbackTemplate = "已写完资料分析P14第1-8题并对完错因，接下来休息5m",
                            )
                            if (!allowPass) {
                                Toast.makeText(this@FocusLockActivity, msg, Toast.LENGTH_LONG).show()
                                return@setOnClickListener
                            }
                            Toast.makeText(this@FocusLockActivity, msg, Toast.LENGTH_LONG).show()
                        }
                        dialog.dismiss()
                        synchronized(SETTLE_LOCK) {
                            completedSettled = true
                            val elapsedSec = ((System.currentTimeMillis() - lockStartWallMs) / 1000L).toInt().coerceAtLeast(60)
                            val reward = when {
                                elapsedMin >= 35 -> BreakBankPolicy.REWARD_SESSION_45_MIN
                                elapsedMin >= 10 -> BreakBankPolicy.REWARD_MICRO_15_20_MIN
                                else -> 2
                            }
                            MicroBlockService.stop(this@FocusLockActivity)
                            val newBal = YumaoPrefs.addBreakBankMinutes(this@FocusLockActivity, reward)
                            val db = YumaoDb.get(this@FocusLockActivity)
                            db.logDispatchEvent(
                                channel = "focus_lock",
                                target = "提前交卷 ${elapsedMin}m · $lockGoal",
                                outcome = DispatchOutcome.COMPLETED,
                                durationSec = elapsedSec,
                                bankDeltaMin = reward,
                                verdictText = raw,
                            )
                            db.saveMemory("micro_block", "锁机提前交卷 (${elapsedMin}m | +${reward}m)", raw)
                            if (customTaskId.isNotBlank()) {
                                db.markCustomTaskCompletedToday(customTaskId)
                            }
                            val sliceId = YumaoPrefs.activeFocusSliceId(this@FocusLockActivity)
                            if (sliceId.isNotBlank()) {
                                db.markPlanSliceDone(sliceId, true)
                                YumaoPrefs.setActiveFocusSliceId(this@FocusLockActivity, "")
                            }
                            YumaoVoiceSpeaker.speak(this@FocusLockActivity, "已收到实推进度，奖励${reward}分钟放风存款。")
                            activePanel.visibility = View.GONE
                            donePanel.visibility = View.VISIBLE
                            doneSummaryTv.text = "已记录成果「$raw」，实专注 ${elapsedMin}m，入账 +${reward}m（余 ${newBal}m）。"
                        }
                    }
                },
            )
        }.show()
    }

    private fun showBreakoutPenaltySheet() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val elapsedSec = ((System.currentTimeMillis() - lockStartWallMs) / 1000L).toInt().coerceAtLeast(1)
        ClaudeTheme.makeBottomSheetDialog(
            this,
            title = "破锁撤退裁决（罚扣 -5m 存款）",
            subtitle = "禁剪贴板粘贴；若确有突发急事，写明具体原因后记录破锁档案",
        ) { col, dialog ->
            val et = ClaudeTheme.makeNoPasteEditText(this, dark, "写明真实中断原因（如：家人来电需下楼取快递，≥8字）").apply {
                minLines = 2
            }
            col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
            col.addView(
                ClaudeTheme.makeTerracottaButton(this, "继续死守锁机（不退）").apply {
                    setOnClickListener { dialog.dismiss() }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
            col.addView(
                ClaudeTheme.makeStoneButton(this, dark, "接受 -5m 罚扣并破锁退出").apply {
                    setTextColor(ClaudeTheme.errRed())
                    setOnClickListener {
                        val reason = et.text.toString().trim()
                        val check = AntiFluffValidator.validate(reason, minChars = 8, requireConcreteFact = false)
                        if (!check.passed) {
                            breakoutAttempts += 1
                            val (allowPass, msg) = AntiFluffValidator.friendlyAntiDeadlockGuidance(
                                baseReason = "原因太敷衍：${check.reason}",
                                attemptRound = breakoutAttempts,
                                fallbackTemplate = "家人来电需下楼取快递，约10分钟后回来继续",
                            )
                            if (!allowPass) {
                                Toast.makeText(this@FocusLockActivity, msg, Toast.LENGTH_LONG).show()
                                return@setOnClickListener
                            }
                            Toast.makeText(this@FocusLockActivity, msg, Toast.LENGTH_LONG).show()
                        }
                        dialog.dismiss()
                        authorizedExit = true
                        completedSettled = true
                        MicroBlockService.stop(this@FocusLockActivity)
                        val newBal = YumaoPrefs.addBreakBankMinutes(this@FocusLockActivity, -5)
                        val db = YumaoDb.get(this@FocusLockActivity)
                        db.logDispatchEvent(
                            channel = "focus_lock",
                            target = "破锁退场 · $lockGoal",
                            outcome = DispatchOutcome.PENALIZED,
                            durationSec = elapsedSec,
                            bankDeltaMin = -5,
                            verdictText = reason,
                        )
                        db.saveMemory("fragment", "锁机破锁罚扣 -5m", "已坚持 ${elapsedSec / 60}m，破锁原因：$reason（余 ${newBal}m）")
                        YumaoVoiceSpeaker.speak(this@FocusLockActivity, "已记录破锁并扣除5分钟放风存款，办完急事立刻回来补齐。")
                        YumaoPrefs.setLastAllowedLockExitWallMs(this@FocusLockActivity, System.currentTimeMillis())
                        Toast.makeText(this@FocusLockActivity, "已破锁并罚扣 -5m（余 ${newBal}m）", Toast.LENGTH_LONG).show()
                        finish()
                    }
                },
            )
        }.show()
    }

    companion object {
        private val SETTLE_LOCK = Any()
        const val EXTRA_START_DURATION_MIN = "start_duration_min"
        const val EXTRA_GOAL_LABEL = "goal_label"
        const val EXTRA_VERDICT_SCRIPT = "verdict_script"
        const val EXTRA_AUTO_FREEZE = "auto_freeze"
        const val EXTRA_CUSTOM_TASK_ID = "custom_task_id"
    }
}
