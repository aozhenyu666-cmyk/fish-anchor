package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AccountabilityEscalator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveKeepaliveAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.LiveEnforcerGateActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight background guardian (zero AccessibilityService, zero Device Owner, zero black-screen bricking):
 * 1. Listens to `ACTION_USER_PRESENT` / `ACTION_SCREEN_OFF` to immediately catch up missed popups
 *    and detect prolonged offline daydreaming (>= 50m screen-off return).
 * 2. Runs a 3-minute off-UI-thread check during active daytime hours to snipe continuous
 *    non-exempt grey-zone leaking (`grey_leak_sniper_min`, default 25m inside a 35m window).
 */
class AnchorGuardianService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoGuardianCheck").apply { isDaemon = true }
    }
    private val checkInFlight = AtomicBoolean(false)
    private var receiverRegistered = false
    private var networkCallbackRegistered = false
    @Volatile private var hadVpnTransport = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (YumaoPrefs.guardianEnabled(this@AnchorGuardianService)) {
                TailscaleBridgeClient.wakeSseAndSync(this@AnchorGuardianService)
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val vpnNow = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            if (hadVpnTransport && !vpnNow) {
                markNetworkOrVpnDrop("vpn_lost")
            }
            hadVpnTransport = vpnNow
        }

        override fun onLost(network: Network) {
            markNetworkOrVpnDrop("network_lost")
            hadVpnTransport = false
        }
    }

    private fun markNetworkOrVpnDrop(tag: String) {
        lastVpnOrNetDropWallMs = System.currentTimeMillis()
        if (AnchorA11yService.latestLiveOnline) {
            TelemetryBlackbox.recordTrace(this, "live", "vpn_or_net_drop", tag)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            val act = intent?.action ?: return
            val now = System.currentTimeMillis()
            when (act) {
                Intent.ACTION_SCREEN_OFF -> {
                    YumaoPrefs.setLastScreenOffWallMs(this@AnchorGuardianService, now)
                }
                Intent.ACTION_USER_PRESENT -> {
                    lastUnlockWallMs = now
                    handleUserUnlock(now)
                }
            }
        }
    }

    private val liveHeartbeat = object : Runnable {
        override fun run() {
            if (!YumaoPrefs.guardianEnabled(this@AnchorGuardianService)) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val interactive = pm?.isInteractive ?: true
            EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(this@AnchorGuardianService)
            if (interactive && YumaoPrefs.floatingCapsuleEnabled(this@AnchorGuardianService)) {
                WindowOverlayGuard.showOrUpdateCapsule(this@AnchorGuardianService)
            }
            if (YumaoPrefs.liveCompanionEnabled(this@AnchorGuardianService) || YumaoPrefs.strictLiveGuardEnabled(this@AnchorGuardianService)) {
                bgExec.execute { runLiveHeartbeatTick(System.currentTimeMillis()) }
            }
            main.postDelayed(this, LIVE_TICK_INTERVAL_MS)
        }
    }

    private fun runLiveHeartbeatTick(now: Long) {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wl = if (pm?.isInteractive == false && YumaoPrefs.todayLiveOnlineSec(this) > 0) {
            runCatching {
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FishAnchor:LiveBeat").apply {
                    acquire(3_000L)
                }
            }.getOrNull()
        } else null
        try {
            runLiveHeartbeatTickInner(now)
        } finally {
            runCatching { if (wl != null && wl.isHeld) wl.release() }
        }
    }

    @Volatile private var lastShizukuTelemetryCheckMs: Long = 0L
    @Volatile private var lastPcAutoSyncWallMs: Long = 0L
    @Volatile private var guardianContinuousLiveSec: Int = 0

    private fun runLiveHeartbeatTickInner(now: Long) {
        ArbiterRuntimeCache.refreshIfStaleSync(this, now)
        if (YumaoPrefs.a11yGuardEnabled(this) && AnchorA11yService.instance == null) {
            if (A11ySelfHealer.attemptAutoHealIfCooledDown(this, now)) {
                TelemetryBlackbox.recordEvent(this, "a11y_self_heal_triggered")
            }
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if ((pm?.isInteractive != false) &&
                !AnchorA11yService.ownUiResumed &&
                !LiveEnforcerGateActivity.isShowing &&
                UsageStatsCollector.hasUsageStatsAccess(this)
            ) {
                val fg = UsageStatsCollector.queryLatestResumedPackageSync(this, 6_000L).orEmpty()
                val isBlacklisted = fg in YumaoPrefs.blacklistPackages(this)
                val activeSinglePass = YumaoPrefs.activeBreakPkg(this) == fg && YumaoPrefs.tempUnfreezeUntilWallMs(this) > now
                val restDayActive = YumaoPrefs.isSyncedRestDayActiveToday(this, now)
                val defLock = EntertainmentFreezeController.evaluateCurrentDefensiveLock(this).shouldKeepLocked
                if (isBlacklisted && defLock && !activeSinglePass && !restDayActive) {
                    main.post {
                        if (AnchorA11yService.instance == null && !LiveEnforcerGateActivity.isShowing) {
                            LiveEnforcerGateActivity.launchA11yRepairRequired(
                                context = this@AnchorGuardianService,
                                blockedAppLabel = fg.substringAfterLast('.'),
                            )
                        }
                    }
                }
            }
        }
        val (hw, eval) = GeminiLiveProbe.resolveLiveEvaluationSync(this, AnchorA11yService.latestFrontPackage, now)
        val liveOn = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera ||
            AnchorA11yService.latestGuidedVisionOverlay || AnchorA11yService.latestGeminiFullscreenLiveUi
        val visionActiveNow = hw.effectiveCamera || hw.effectiveScreenShare || AnchorA11yService.latestGuidedVisionOverlay
        val inGeminiText = eval.state == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState.TEXT_BRAIN_ACTIVE
        AnchorA11yService.latestLiveOnline = liveOn
        AnchorA11yService.latestCameraOrScreenActive = visionActiveNow
        if (liveOn && !visionActiveNow) {
            AnchorA11yService.strictVisionCameraOfflineSec =
                (AnchorA11yService.strictVisionCameraOfflineSec + 15).coerceAtMost(3_600)
        } else {
            AnchorA11yService.strictVisionCameraOfflineSec = 0
        }
        AnchorA11yService.latestLiveFrameworkState = eval.state
        AnchorA11yService.latestLiveYieldReason = eval.yieldReason
        if (eval.state.isSatisfiedForArbiter()) {
            YumaoPrefs.setLastCompanionSeenWallMs(this, now)
        }
        val nm = getSystemService(NotificationManager::class.java)
        runCatching { nm?.notify(NOTIF_ID, buildNotification()) }
        if (liveOn) {
            YumaoPrefs.addTodayLiveOnlineSec(this, 15)
            guardianContinuousLiveSec = (guardianContinuousLiveSec + 15).coerceAtMost(3_600)
            if (LiveCompanionEngine.shouldResetTextRoundOnLive(guardianContinuousLiveSec)) {
                YumaoPrefs.resetContinuousGeminiTextStreakSec(this)
                YumaoPrefs.resetReplyWaitExtUsedInRound(this)
            }
            val prevVoice = YumaoPrefs.lastVoiceActivityWallMs(this)
            if (hw.voicePlayback || prevVoice <= 0L) {
                YumaoPrefs.setLastVoiceActivityWallMs(this, now)
            } else {
                val headset = isHeadsetConnected()
                val outcome = LiveCompanionEngine.evaluateLiveKeepalive(
                    nowMs = now,
                    liveOnline = true,
                    liveMuted = AnchorLiveNotifListener.liveMuted,
                    geminiSpeakingNow = hw.voicePlayback,
                    lastVoiceOrAudioActiveMs = prevVoice,
                    lastHeartbeatMs = YumaoPrefs.lastHeartbeatSpokenWallMs(this),
                    headsetConnected = headset,
                )
                when (outcome.action) {
                    LiveKeepaliveAction.SPEAK_ACOUSTIC -> {
                        val verdict = YumaoVoiceSpeaker.speakAcousticToGeminiLive(
                            this,
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind.LIVE_KEEPALIVE,
                            YumaoPrefs.pinnedFocusAnchor12(this),
                        )
                        if (verdict.allowSpeak) {
                            YumaoPrefs.setLastHeartbeatSpokenWallMs(this, now)
                            YumaoPrefs.setLastLiveHeartbeatWallMs(this, now)
                        }
                    }
                    LiveKeepaliveAction.HEADSET_WHISPER -> {
                        YumaoPrefs.setLastHeartbeatSpokenWallMs(this, now)
                        YumaoPrefs.setLastLiveHeartbeatWallMs(this, now)
                        YumaoVoiceSpeaker.speakPrivateHeadsetCoach(this, outcome.prompt, forceSpeakerIfStrict = false)
                        TelemetryBlackbox.recordEvent(this, "live_keepalive_headset_whisper")
                        runCatching {
                            val vib = if (Build.VERSION.SDK_INT >= 31) {
                                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
                            } else {
                                @Suppress("DEPRECATION")
                                getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                            }
                            if (vib != null && vib.hasVibrator()) {
                                vib.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0L, 70L, 60L, 70L), -1))
                            }
                        }
                    }
                    LiveKeepaliveAction.MUTED_REMINDER -> {
                        YumaoPrefs.setLastHeartbeatSpokenWallMs(this, now)
                        TelemetryBlackbox.recordEvent(this, "live_keepalive_muted_warn")
                        if (headset) {
                            YumaoVoiceSpeaker.speakPrivateHeadsetCoach(this, outcome.prompt, forceSpeakerIfStrict = false)
                        } else {
                            val pmScreen = getSystemService(Context.POWER_SERVICE) as? PowerManager
                            if (pmScreen?.isInteractive != false) {
                                main.post {
                                    android.widget.Toast.makeText(
                                        this@AnchorGuardianService,
                                        "⚠️ ${outcome.prompt}",
                                        android.widget.Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        }
                    }
                    LiveKeepaliveAction.NONE -> {}
                }
            }
            val strictVisionVerdict = LiveCompanionEngine.evaluateStrictVisionCamera(
                strictCameraEnabled = YumaoPrefs.strictVisionCameraEnabled(this),
                liveOnline = true,
                cameraOrScreenActive = visionActiveNow,
                cameraYieldActive = now < YumaoPrefs.connectingProtectUntilWallMs(this) ||
                    AnchorA11yService.verificationOrQuizShowing ||
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy.isCameraQrOrPermissionPackage(
                        AnchorA11yService.latestFrontPackage,
                    ),
                cameraOfflineSec = AnchorA11yService.strictVisionCameraOfflineSec,
                lastAlertWallMs = YumaoPrefs.lastStrictVisionAlertWallMs(this),
                nowWallMs = now,
            )
            if (strictVisionVerdict.shouldAlert) {
                YumaoPrefs.setLastStrictVisionAlertWallMs(this, now)
                TelemetryBlackbox.recordTrace(this, "live", "strict_vision_camera_drop", "${strictVisionVerdict.cameraOfflineSec}s")
                if (isHeadsetConnected()) {
                    YumaoVoiceSpeaker.speakPrivateHeadsetCoach(this, strictVisionVerdict.alertPrompt, forceSpeakerIfStrict = false)
                } else {
                    val pmScreen = getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pmScreen?.isInteractive != false) {
                        main.post {
                            android.widget.Toast.makeText(
                                this@AnchorGuardianService,
                                "📷 ${strictVisionVerdict.alertPrompt}",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }
            }
        } else {
            guardianContinuousLiveSec = 0
            YumaoPrefs.setLastVoiceActivityWallMs(this, 0L)
            if (inGeminiText && AnchorA11yService.instance == null) {
                YumaoPrefs.addTodayGeminiTextUsedSec(this, 15)
            }
        }

        runCatching {
            val headsetConnectedNow = YumaoVoiceSpeaker.isHeadsetConnected(this)
            val coachEnabled = YumaoPrefs.headsetPrivateCoachEnabled(this)
            val focusRunning = YumaoPrefs.microBlockEndWallMs(this) > now
            if (headsetConnectedNow && coachEnabled && !focusRunning) {
                val calCoach = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val lastProgMs = YumaoPrefs.lastProductiveProgressWallMs(this).let { if (it > 0L) it else now }
                val idleMin = ((now - lastProgMs).coerceAtLeast(0L) / 60_000L).toInt()
                val dbCoach = YumaoDb.get(this)
                val todayKey = YumaoDb.todayKey(now)
                val dueFsrs = dbCoach.listDueFsrsAssets(now, 1).firstOrNull()?.topic.orEmpty()
                val doneSlots = dbCoach.countTodayVerificationUnits(todayKey).first
                val bp = YumaoPrefs.pinnedFocusAnchor12(this)
                val coachDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetCognitiveCoachEngine.evaluate(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetCoachInput(
                        headsetConnected = true,
                        coachEnabled = true,
                        hourOfDay = calCoach.get(Calendar.HOUR_OF_DAY),
                        minuteOfHour = calCoach.get(Calendar.MINUTE),
                        nowWallMs = now,
                        lastSpokenWallMs = YumaoPrefs.lastHeadsetCoachSpokenWallMs(this),
                        focusSliceRunning = false,
                        idleOrDriftMin = idleMin,
                        dueFsrsTopic = dueFsrs,
                        currentBreakpoint = bp,
                        todayDoneSlots = doneSlots,
                    ),
                )
                if (coachDec.shouldSpeak && allowGovernorDispatch(
                        nowWall = now,
                        priority = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority.P3_AMBIENT_NUDGE,
                        sourceTag = "headset_${coachDec.reasonCode.lowercase()}",
                        reason = coachDec.notifTitle,
                    )
                ) {
                    YumaoPrefs.setLastHeadsetCoachSpokenWallMs(this, now)
                    YumaoVoiceSpeaker.speakPrivateHeadsetCoach(this, coachDec.spokenScript, forceSpeakerIfStrict = false)
                    TelemetryBlackbox.recordEvent(this, "headset_coach_${coachDec.reasonCode.lowercase()}")
                    val openGraphPi = PendingIntent.getActivity(
                        this,
                        NOTIF_ID + 11,
                        Intent(this, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ThinkingGraphActivity::class.java).apply {
                            putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ThinkingGraphActivity.EXTRA_INITIAL_MOVE, coachDec.suggestedMove)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    @Suppress("DEPRECATION")
                    val nb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Notification.Builder(this, CHANNEL_ID)
                    } else {
                        Notification.Builder(this)
                    }
                    nm?.notify(
                        NOTIF_ID + 11,
                        nb.setSmallIcon(R.drawable.ic_stat_live)
                            .setContentTitle(coachDec.notifTitle)
                            .setContentText(coachDec.spokenScript.take(80))
                            .setAutoCancel(true)
                            .setContentIntent(openGraphPi)
                            .build(),
                    )
                }
            }
        }
    }

    private fun allowGovernorDispatch(
        nowWall: Long,
        priority: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority,
        sourceTag: String,
        reason: String,
        recordIfAllowed: Boolean = true,
    ): Boolean {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowWall }
        val dayKey = YumaoDb.todayKey(nowWall)
        val curfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            YumaoPrefs.nightCurfewPolicy(this),
            dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
        )
        val inL0 = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
            .evaluateRecoveryWindow(YumaoPrefs.l0RecoveryUntilWallMs(this), nowWall).active
        val persistentProactive = YumaoPrefs.persistentProactiveEnabled(this)
        val verdict = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.evaluate(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernorInput(
                priority = priority,
                sourceTag = sourceTag,
                nowWallMs = nowWall,
                lastAnyProactiveWallMs = YumaoPrefs.lastGlobalProactiveWallMs(this),
                proactiveCountToday = YumaoPrefs.todayGlobalProactiveCount(this, dayKey),
                dailyCap = if (persistentProactive) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.PERSISTENT_DAILY_CAP else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_DAILY_CAP,
                minGapMinutes = if (persistentProactive) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.PERSISTENT_MIN_GAP_MIN else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_MIN_GAP_MIN,
                focusSliceRunning = YumaoPrefs.microBlockEndWallMs(this) > nowWall,
                breakPassActive = YumaoPrefs.tempUnfreezeUntilWallMs(this) > nowWall,
                geminiLiveOnline = AnchorA11yService.latestLiveOnline,
                ownUiActive = AnchorA11yService.ownUiResumed || io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing,
                inL0Recovery = inL0,
                curfewStage = curfewStage,
                mutedUntilWallMs = YumaoPrefs.globalSchedulerMutedUntilWallMs(this),
                unansweredPopupStreak = YumaoPrefs.unansweredPopupStreak(this),
                persistentActiveMode = persistentProactive,
            ),
        )
        if (!verdict.allowed) {
            TelemetryBlackbox.recordEvent(this, "governor_skip_${verdict.reasonCode}")
            return false
        }
        if (recordIfAllowed) {
            YumaoPrefs.recordGlobalProactiveFire(this, dayKey, nowWall, sourceTag, reason)
        }
        return true
    }

    private fun isHeadsetConnected(): Boolean = runCatching {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
    }.getOrDefault(false)

    private fun runProactiveDepartmentCheck(nowWall: Long) {
        if (!YumaoPrefs.a11yGuardEnabled(this)) return
        if (AnchorA11yService.ownUiResumed || io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing) return
        if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                AnchorA11yService.latestFrontPackage,
                nowWall,
                YumaoPrefs.blacklistPackages(this),
            )
        ) return
        if (YumaoPrefs.sanctuaryMode(this) == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) return
        if (YumaoPrefs.isSanctuaryTrialPaused(this, nowWall)) return
        val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        if (pm?.isInteractive == false || km?.isKeyguardLocked == true) return
        if (YumaoPrefs.activeBreakPkg(this).isNotBlank() && nowWall < YumaoPrefs.tempUnfreezeUntilWallMs(this)) return

        val dayKey = YumaoDb.todayKey(nowWall)
        if (!allowGovernorDispatch(
                nowWall = nowWall,
                priority = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority.P3_AMBIENT_NUDGE,
                sourceTag = "dept_schedule",
                reason = "部门例行巡检",
                recordIfAllowed = false,
            )
        ) {
            return
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowWall }
        val db = YumaoDb.get(this)
        val openSlices = db.listTodaySlices(dayKey).count { it.status != "done" }
        val doneSlots = db.countTodayVerificationUnits(dayKey).first
        val triggered = YumaoPrefs.triggeredDeptSlotsForDay(this, dayKey)

        val due = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveDepartmentScheduleEngine.decideDueDepartmentSlot(
            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
            minuteOfHour = cal.get(Calendar.MINUTE),
            openSlicesCount = openSlices,
            todayDoneSlots = doneSlots,
            alreadyTriggeredSlots = triggered,
        ) ?: return

        YumaoPrefs.markDeptSlotTriggered(this, dayKey, due.slotKey)
        YumaoPrefs.recordGlobalProactiveFire(this, dayKey, nowWall, due.slotKey, due.departmentName)
        TelemetryBlackbox.recordEvent(this, "proactive_${due.slotKey}")
        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
            context = this,
            cardCode = due.forceCardCode,
            reason = due.promptReason,
        )
    }

    private val periodicCheck = object : Runnable {
        override fun run() {
            if (!YumaoPrefs.guardianEnabled(this@AnchorGuardianService)) {
                stopForegroundCompat()
                stopSelf()
                return
            }
            if (checkInFlight.compareAndSet(false, true)) {
                bgExec.execute {
                    try {
                        runGreyLeakCheck(System.currentTimeMillis())
                UsageStatsCollector.refreshAsyncIfStale(this@AnchorGuardianService, maxAgeMs = 120_000L)
                val tickNow = System.currentTimeMillis()
                runProactiveDepartmentCheck(tickNow)
                RefreezeAlarmReceiver.evaluateAndRemindAntiBypassIfNeeded(this@AnchorGuardianService, tickNow)
                TailscaleBridgeClient.ensureSseStreamRunning(this@AnchorGuardianService)
                val tsCfg = YumaoPrefs.tailscaleBridgeConfig(this@AnchorGuardianService)
                if (tsCfg.autoSyncEnabled &&
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol.normalizeHost(tsCfg.host).isNotEmpty() &&
                    (tickNow - lastPcAutoSyncWallMs) >= 120_000L
                ) {
                    lastPcAutoSyncWallMs = tickNow
                    TailscaleBridgeClient.syncToObsidianPcAsync(this@AnchorGuardianService) { _, _ -> }
                }
                if (tickNow - lastShizukuTelemetryCheckMs >= 30 * 60_000L) {
                    lastShizukuTelemetryCheckMs = tickNow
                    val (shzOk, _) = EntertainmentFreezeController.isShizukuReady()
                    TelemetryBlackbox.recordEvent(
                        this@AnchorGuardianService,
                        if (shzOk) "shizuku_online_checks" else "shizuku_offline_checks",
                    )
                    TelemetryBlackbox.pushTodayToGitHubAsync(this@AnchorGuardianService, force = false)
                }
                    } finally {
                        checkInFlight.set(false)
                    }
                }
            }
            main.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunningFlag.set(true)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenReceiver, filter)
            }
            receiverRegistered = true
        }
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = (cm != null)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        if (!YumaoPrefs.guardianEnabled(this)) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        main.removeCallbacks(periodicCheck)
        main.removeCallbacks(liveHeartbeat)
        main.postDelayed(periodicCheck, 20_000L)
        main.postDelayed(liveHeartbeat, LIVE_TICK_INTERVAL_MS)
        RefreezeAlarmReceiver.performLogicalRolloverIfNeeded(this)
        RefreezeAlarmReceiver.scheduleNextDayPhaseAlarm(this)
        RefreezeAlarmReceiver.scheduleNextDayWatchdogTick(this)
        RefreezeAlarmReceiver.scheduleNightCurfewAlarms(this)
        YumaoKeepAliveJobService.schedulePersistedWatchdog(this)
        TailscaleBridgeClient.ensureSseStreamRunning(this)
        if (YumaoPrefs.floatingCapsuleEnabled(this)) {
            WindowOverlayGuard.showOrUpdateCapsule(this)
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (YumaoPrefs.guardianEnabled(this)) {
            TelemetryBlackbox.recordEvent(this, "guardian_task_removed_revive")
            RefreezeAlarmReceiver.scheduleGuardianRevive(this, 3_500L)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isRunningFlag.set(false)
        main.removeCallbacks(periodicCheck)
        main.removeCallbacks(liveHeartbeat)
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        if (networkCallbackRegistered) {
            runCatching {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(networkCallback)
            }
            networkCallbackRegistered = false
        }
        bgExec.shutdownNow()
        super.onDestroy()
    }

    private fun handleUserUnlock(now: Long) {
        RefreezeAlarmReceiver.performLogicalRolloverIfNeeded(this, now)
        EntertainmentFreezeController.enforceDefensiveLockIfNeeded(this, "unlock")
        if (!YumaoPrefs.guardianEnabled(this)) return
        bgExec.execute {
            RefreezeAlarmReceiver.postShizukuOfflineBootAlertIfNeeded(this, now)
        }

        if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                AnchorA11yService.latestFrontPackage,
                now,
                YumaoPrefs.blacklistPackages(this),
            )
        ) return

        // Mandatory Emergency Receipt gate takes top priority after emergency pass expiry
        val pendingReceipt = YumaoPrefs.emergencyPendingReceiptLabel(this)
        if (pendingReceipt.isNotBlank() && WindowOverlayGuard.canRenderOverlay(this) && !AnchorA11yService.ownUiResumed) {
            WindowOverlayGuard.showEmergencyReceiptOverlay(this, pendingReceipt)
            return
        }

        val rules = YumaoDb.get(this).rulesMap()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
        val lastOff = YumaoPrefs.lastScreenOffWallMs(this)
        val screenOffMin = if (lastOff > 0L && now >= lastOff) ((now - lastOff) / 60_000L).toInt() else 0
        val idleCooldownOk = (now - YumaoPrefs.lastIdleRetroPopupWallMs(this)) >= 45 * 60_000L

        val unlockTrigger = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.evaluateUnlockTrigger(
            hourOfDay = hour,
            minuteOfHour = minute,
            morningIgnitedToday = YumaoPrefs.morningIgnitedLogicalDay(this) == logicalDay,
            middayRecalibratedToday = YumaoPrefs.middayRecalibratedLogicalDay(this) == logicalDay,
            eveningWrappedToday = YumaoPrefs.eveningWrappedLogicalDay(this) == logicalDay,
            screenOffDurationMin = screenOffMin,
            activeFocusRunning = YumaoPrefs.microBlockEndWallMs(this) > now,
            activeBreakRunning = YumaoPrefs.tempUnfreezeUntilWallMs(this) > now,
            idleCooldownOk = idleCooldownOk,
        )
        if (unlockTrigger != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnlockTriggerKind.NONE &&
            WindowOverlayGuard.canRenderOverlay(this) &&
            !AnchorA11yService.ownUiResumed
        ) {
            when (unlockTrigger) {
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnlockTriggerKind.MORNING_IGNITION -> {
                    val mCfg = YumaoPrefs.morningRitualConfig(this).normalized()
                    if (mCfg.enabled && YumaoPrefs.morningRitualDoneLogicalDay(this) != logicalDay) {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MorningRitualActivity.launch(this)
                    } else {
                        WindowOverlayGuard.showMorningIgnitionOverlay(this)
                    }
                    return
                }
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnlockTriggerKind.MIDDAY_RECALIBRATE -> {
                    WindowOverlayGuard.showMiddayRecalibrateOverlay(this)
                    return
                }
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnlockTriggerKind.EVENING_WRAP_UP -> {
                    WindowOverlayGuard.showEveningWrapUpOverlay(this)
                    return
                }
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnlockTriggerKind.IDLE_RETRO_CAPTURE -> {
                    YumaoPrefs.setLastScreenOffWallMs(this, 0L)
                    YumaoPrefs.setLastIdleRetroPopupWallMs(this, now)
                    WindowOverlayGuard.showIdleRetroCaptureOverlay(this, screenOffMin)
                    return
                }
            }
        }

        if (ProactiveCardEngine.shouldSuppressPopup(
                nowWallMs = now,
                microBlockEndWallMs = YumaoPrefs.microBlockEndWallMs(this),
                tempBreakEndWallMs = YumaoPrefs.tempUnfreezeUntilWallMs(this),
                screenInteractive = true,
                rules = rules,
            )
        ) {
            return
        }

        if (ProactivePushRouter.launchPendingIfAny(this)) {
            return
        }

        // V25.0 Proactive Unlock Micro-Spark when unlocked after idle daytime gap
        bgExec.execute { evaluateProactiveRhythmAsync(now, isUnlockEvent = true, screenOffMin = screenOffMin) }
    }

    private fun runGreyLeakCheck(now: Long) {
        EntertainmentFreezeController.enforceDefensiveLockIfNeeded(this, "periodic")
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive == false) return
        if (!UsageStatsCollector.hasUsageStatsAccess(this)) return

        // Audit active declared single-app break for multi-app hopping violations
        if (YumaoPrefs.tempUnfreezeUntilWallMs(this) > now && !YumaoPrefs.activeBreakPenaltyApplied(this)) {
            val audit = UsageStatsCollector.auditActiveBreakHoppingSync(this)
            if (audit != null && audit.violated) {
                YumaoPrefs.markActiveBreakPenaltyApplied(this)
                val rem = YumaoPrefs.addBreakBankMinutes(this, -audit.penaltyMin)
                YumaoDb.get(this).saveMemory(
                    kind = "system_audit",
                    title = "⚠️ 放风切屏违约罚扣 -${audit.penaltyMin}m",
                    content = "${audit.reason} 当前放风存款余额 ${rem}m。",
                )
                main.post {
                    RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(this@AnchorGuardianService)
                    RefreezeAlarmReceiver.postNotification(
                        this@AnchorGuardianService,
                        7209,
                        "⚠️ 放风违约罚扣 -${audit.penaltyMin}m（余额 ${rem}m）",
                        audit.reason,
                    )
                }
            }
        }

        val rules = YumaoDb.get(this).rulesMap()
        if (ProactiveCardEngine.shouldSuppressPopup(
                nowWallMs = now,
                microBlockEndWallMs = YumaoPrefs.microBlockEndWallMs(this),
                tempBreakEndWallMs = YumaoPrefs.tempUnfreezeUntilWallMs(this),
                screenInteractive = true,
                rules = rules,
            )
        ) {
            return
        }

        // 1. Escalate if user ignored / swiped away a dispatched popup notification >= 12m
        val dispatchedAt = YumaoPrefs.lastPopupDispatchedWallMs(this)
        if (dispatchedAt > 0L && (now - dispatchedAt) >= AccountabilityEscalator.IGNORED_POPUP_TIMEOUT_MIN * 60_000L) {
            YumaoPrefs.setLastPopupDispatchedWallMs(this, 0L)
            val outcome = AccountabilityEscalator.onPopupEscapedOrIgnored(YumaoPrefs.unansweredPopupStreak(this))
            YumaoPrefs.setUnansweredPopupStreak(this, outcome.nextStreak)
            if (outcome.breakBankPenaltyMin > 0) {
                YumaoPrefs.addBreakBankMinutes(this, -outcome.breakBankPenaltyMin)
            }
            if (outcome.tightenBlacklist) {
                EntertainmentFreezeController.freezeBlacklist(this, "ignored_popup_escalation")
            }
            YumaoDb.get(this).saveMemory(
                kind = "system_audit",
                title = "⚠️ ${outcome.tier.label}",
                content = outcome.bannerMessage,
            )
            main.post {
                ProactivePushRouter.dispatchSmartPush(
                    this@AnchorGuardianService,
                    triggerReasonOverride = outcome.bannerMessage,
                    rescueMode = outcome.activateRescueMode,
                )
            }
            return
        }

        // 2. Post-Gemini 10-second debrief nudge (paused 20s..4m ago after >=2m active session)
        val geminiSnap = runCatching { GeminiLiveProbe.collectSnapshotSync(this) }.getOrNull()
        if (geminiSnap != null && !geminiSnap.audioInComm && geminiSnap.usage.todayMin >= 2 &&
            geminiSnap.usage.lastActiveWallMs > 0L &&
            (now - geminiSnap.usage.lastActiveWallMs) in 20_000L..(4 * 60_000L) &&
            (now - YumaoPrefs.lastGeminiDebriefWallMs(this)) >= 25 * 60_000L &&
            allowGovernorDispatch(now, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority.P2_DRIFT_RESCUE, "gemini_debrief", "Gemini聊后10s收口")
        ) {
            YumaoPrefs.setLastGeminiDebriefWallMs(this, now)
            main.post {
                ProactivePushRouter.dispatchSmartPush(
                    this@AnchorGuardianService,
                    triggerReasonOverride = "刚聊完 Gemini（${geminiSnap.usage.todayMin}m）· 10 秒落账防忘",
                    forceStage = FeaturePushStage.GEMINI_VOICE_STAGE,
                    debriefMode = true,
                )
            }
            return
        }

        val cooldownMs = 30 * 60_000L
        if (now - YumaoPrefs.lastGreyLeakPopupWallMs(this) < cooldownMs) return

        val limit = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_GREY_LEAK_SNIPER_MIN, 25).coerceIn(15, 60)
        val leakMin = UsageStatsCollector.queryRecentGreyLeakMinSync(this, windowMin = 35)
        if (leakMin >= limit && allowGovernorDispatch(now, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority.P2_DRIFT_RESCUE, "grey_leak_sniper", "灰区漏电狙击")) {
            YumaoPrefs.setLastGreyLeakPopupWallMs(this, now)
            main.post {
                ProactivePushRouter.dispatchSmartPush(
                    this@AnchorGuardianService,
                    triggerReasonOverride = "⚠️ 灰区连续漏电狙击：近 35m 内微信/浏览器累计 ${leakMin}m（阈值 ${limit}m）",
                    forceCognitiveKind = ProactiveCardKind.USAGE_MIRROR,
                )
            }
            return
        }

        // 2. Awake idle-drift check: phone unlocked repeatedly for >= 45m while core study + AI stalled
        val todaySum = YumaoDb.get(this).summarizeDays(1).firstOrNull()
        if (todaySum != null) {
            val anchorMs = YumaoPrefs.lastDriftAnchorWallMs(this)
            if (anchorMs == 0L) {
                YumaoPrefs.updateDriftAnchor(this, now, todaySum.coreInvestedMin, todaySum.unlockCount)
            } else if (AccountabilityEscalator.shouldTriggerIdleDriftNudge(
                    nowWallMs = now,
                    lastActiveAnchorWallMs = anchorMs,
                    todayCoreMin = todaySum.coreInvestedMin,
                    lastRecordedCoreMin = YumaoPrefs.lastDriftCoreMin(this),
                    todayUnlocks = todaySum.unlockCount,
                    lastRecordedUnlocks = YumaoPrefs.lastDriftUnlocks(this),
                ) && allowGovernorDispatch(now, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority.P2_DRIFT_RESCUE, "idle_drift_nudge", "空转破冰直推")
            ) {
                YumaoPrefs.updateDriftAnchor(this, now, todaySum.coreInvestedMin, todaySum.unlockCount)
                YumaoPrefs.setLastGreyLeakPopupWallMs(this, now)
                main.post {
                    ProactivePushRouter.dispatchSmartPush(
                        this@AnchorGuardianService,
                        triggerReasonOverride = "近 45m 解锁频繁且正事 0 推进，直接开一局 15/45m 专注",
                        forceStage = FeaturePushStage.FOCUS_LAUNCHPAD,
                    )
                }
            } else if (todaySum.coreInvestedMin > YumaoPrefs.lastDriftCoreMin(this)) {
                YumaoPrefs.updateDriftAnchor(this, now, todaySum.coreInvestedMin, todaySum.unlockCount)
            }
        }

        // V25.0 Proactive Stall / FSRS Due Mistake Nudge
        evaluateProactiveRhythmAsync(now, isUnlockEvent = false, screenOffMin = 0)
    }

    private fun evaluateProactiveRhythmAsync(now: Long, isUnlockEvent: Boolean, screenOffMin: Int) {
        if (!YumaoPrefs.proactiveRhythmEnabled(this)) return
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val curfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
            hour,
            minute,
            YumaoPrefs.nightCurfewPolicy(this),
            dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
        )
        val today = YumaoDb.todayKey(now)
        val db = YumaoDb.get(this)
        val lastProgress = YumaoPrefs.lastProductiveProgressWallMs(this)
        val minSinceProgress = if (lastProgress > 0L) ((now - lastProgress) / 60_000L).toInt() else 999
        val lastNudge = YumaoPrefs.lastProactiveRhythmWallMs(this)
        val minSinceNudge = if (lastNudge > 0L) ((now - lastNudge) / 60_000L).toInt() else 999
        val dueFsrs = runCatching {
            val all = db.listAllFsrsAssets(40)
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedFsrsMemoryEngine.pickDueAssets(
                all,
                now,
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsOutlet.SANCTUARY_RECALL,
                10,
            ).size
        }.getOrDefault(0)
        val verifiedSlots = runCatching { db.countTodayVerificationUnits().first }.getOrDefault(0)

        val decision = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveRhythmEngine.evaluate(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveRhythmInput(
                hourOfDay = hour,
                minuteOfHour = minute,
                curfewStage = curfewStage,
                proactiveEnabled = YumaoPrefs.proactiveRhythmEnabled(this),
                activeFocusRunning = YumaoPrefs.microBlockEndWallMs(this) > now,
                activeBreakRunning = YumaoPrefs.tempUnfreezeUntilWallMs(this) > now,
                screenOffDurationMin = screenOffMin,
                minutesSinceLastProgress = minSinceProgress,
                minutesSinceLastNudge = minSinceNudge,
                nudgesTodayCount = YumaoPrefs.todayProactiveRhythmCount(this, today),
                dueFsrsCount = dueFsrs,
                todayVerifiedSlots = verifiedSlots,
                isUnlockEvent = isUnlockEvent,
            ),
        )
        if (decision.kind == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveNudgeKind.NONE) return
        if (!allowGovernorDispatch(now, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority.P1_STATE_TRIGGER, decision.kind.code, decision.title)) {
            return
        }
        YumaoPrefs.incrementTodayProactiveRhythmCount(this, today, now)

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val interactive = pm?.isInteractive ?: true
        main.post {
            if (interactive && WindowOverlayGuard.canRenderOverlay(this@AnchorGuardianService) && !AnchorA11yService.ownUiResumed) {
                WindowOverlayGuard.showProactiveRhythmOverlay(
                    context = this@AnchorGuardianService,
                    title = decision.title,
                    subtitle = decision.subtitle,
                    primaryLabel = decision.primaryActionLabel,
                    secondaryLabel = decision.secondaryActionLabel,
                    targetQuizCount = decision.targetQuizCount,
                    isSliceClosure = false,
                )
            } else {
                RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(this@AnchorGuardianService)
                val sprintIntent = Intent(this@AnchorGuardianService, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.EXTRA_VERIFY_SPRINT, true)
                    putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.EXTRA_TARGET_COUNT, decision.targetQuizCount)
                    putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.EXTRA_SPRINT_ANCHOR, YumaoPrefs.pinnedFocusAnchor12(this@AnchorGuardianService))
                }
                val pi = PendingIntent.getActivity(
                    this@AnchorGuardianService,
                    7341,
                    sprintIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val nm = getSystemService(NotificationManager::class.java)
                val nb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Notification.Builder(this@AnchorGuardianService, CHANNEL_ID)
                } else {
                    @Suppress("DEPRECATION")
                    Notification.Builder(this@AnchorGuardianService)
                }
                nm?.notify(
                    7341,
                    nb.setSmallIcon(R.drawable.ic_stat_live)
                        .setContentTitle(decision.title)
                        .setContentText(decision.subtitle)
                        .setAutoCancel(true)
                        .setContentIntent(pi)
                        .build(),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "语锚轻守卫常驻感知", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun buildNotification(): Notification {
        val now = System.currentTimeMillis()
        val phase = GeminiLiveProbe.resolveCurrentDayPhase(this, now)
        val liveSt = AnchorA11yService.latestLiveFrameworkState
        val anchor = YumaoPrefs.pinnedFocusAnchor12(this).ifBlank { "等待定焦点" }
        val openPi = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        return b.setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("${phase.shortTag} · $anchor")
            .setContentText("${liveSt.label} | 24h全天调度保活运行中")
            .setOngoing(true)
            .setContentIntent(openPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "yumao_guardian_channel"
        private const val NOTIF_ID = 7309
        private const val CHECK_INTERVAL_MS = 3 * 60_000L
        private const val LIVE_TICK_INTERVAL_MS = 15_000L
        private val isRunningFlag = AtomicBoolean(false)
        @Volatile var lastVpnOrNetDropWallMs: Long = 0L
        @Volatile var lastUnlockWallMs: Long = 0L

        fun isRunning(): Boolean = isRunningFlag.get()

        fun startIfEnabled(context: Context) {
            val app = context.applicationContext ?: context
            if (!YumaoPrefs.guardianEnabled(app)) return
            val intent = Intent(app, AnchorGuardianService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(intent)
                } else {
                    app.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val app = context.applicationContext ?: context
            runCatching { app.stopService(Intent(app, AnchorGuardianService::class.java)) }
        }
    }
}
