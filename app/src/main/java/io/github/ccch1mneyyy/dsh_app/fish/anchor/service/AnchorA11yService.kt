package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppHoppingDetector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiDispatchOrder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InterceptCircuitBreaker
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveEnforcerConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveGateContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LivePresenceEnforcerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.LiveEnforcerGateActivity

/**
 * V12 Hardened Single Active Arbiter Foreground Accessibility Guard:
 * - OS-level dynamic IME immunity (InputMethodManager + TYPE_INPUT_METHOD filter -> 0% false lock on Doubao/Sogou/etc.).
 * - Strict window-type & SystemUI transient filter + UsageEvents cross-check -> zero overlay flicker/vanish.
 * - Accurate "随行视界" ("关" vs ON) node classifier + 1-tap accessibility trigger.
 * - Automatic throttled Gemini `【语锚调度】` harvester + Option A confirm sheet on exit/capsule tap.
 * - Physically isolated `GuardLockChannel` vs `UserModalChannel` + `GLOBAL_ACTION_HOME` kick on Tier 3 blocks.
 */
class AnchorA11yService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    internal val trailLiveSwitch by lazy { TrailLiveSwitch(this) }
    private val geminiEntry = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiConnectionEntry()
    private var workerThread: HandlerThread? = null
    @Volatile private var workerHandler: Handler? = null
    private val circuitBreaker = InterceptCircuitBreaker()
    private val hoppingDetector = AppHoppingDetector()
    @Volatile private var detectedHomes: Set<String> = emptySet()
    @Volatile private var lastImeRefreshElapsedMs: Long = 0L
    @Volatile private var lastHelperRefreshElapsedMs: Long = 0L
    @Volatile private var lastWindowScanElapsedMs: Long = 0L
    @Volatile private var lastHarvestScanElapsedMs: Long = 0L
    @Volatile private var lastArbiterEvalMs: Long = 0L
    @Volatile private var lastBlockedPkg: String = ""
    @Volatile private var lastBlockedAtMs: Long = 0L
    @Volatile private var lastAutoInjectBriefHash: String = ""
    @Volatile private var lastStudyMediaTitleSeen: String = ""
    @Volatile private var studyMediaAccumulatedTicks: Int = 0
    @Volatile private var prevLiveWasOnline: Boolean = false
    @Volatile private var firstOfflineWallMs: Long = 0L
    @Volatile private var lastTaintWarnedCode: String = ""
    @Volatile private var lastEmptyChatNudgeWallMs: Long = 0L
    @Volatile private var scheduledEscalationForAnchorMs: Long = 0L
    @Volatile private var prevHwLiveOnlineForStrikes: Boolean = false
    @Volatile private var lastGateLaunchWallMs: Long = 0L
    @Volatile private var desktopEnteredWallMs: Long = 0L
    @Volatile private var lastFrictionShownPkg: String = ""
    @Volatile private var lastFrictionShownAtMs: Long = 0L
    @Volatile private var lastWinChangedScanMs: Long = 0L
    @Volatile private var lastInstantTamperCheckMs: Long = 0L
    @Volatile private var continuousLiveOnlineSec: Int = 0

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            main.post { block() }
        }
    }

    private fun checkSettingsAntiTamper(app: Context, front: String, nowWall: Long): Boolean {
        if (!YumaoPrefs.antiUninstallEnabled(app)) return false
        if (YumaoPrefs.isMaintenanceWindowActive(app, nowWall)) return false
        val protectActive = YumaoPrefs.a11yGuardEnabled(app) ||
            YumaoDeviceAdminReceiver.isAdminActive(app) ||
            YumaoPrefs.sanctuaryMode(app) == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.STRICT_PORTAL
        if (!protectActive) return false
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val screenLines = try {
            collectCompactText(root).lines().filter { it.isNotBlank() }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
        }
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveBackpressureEngine.isSettingsTamperTarget(
            frontPkg = front,
            windowTexts = screenLines,
            maintenanceWindowActive = false,
        )
    }

    private val arbiterWatchdog = object : Runnable {
        override fun run() {
            val app = applicationContext ?: this@AnchorA11yService
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val interactive = pm?.isInteractive ?: true
            lastWatchdogTickMs = System.currentTimeMillis()
            if (!interactive) {
                TelemetryBlackbox.recordScreenOff()
                A11yUsageStopwatch.resetGapOnScreenOff()
                (workerHandler ?: main).postDelayed(this, 5_000L)
                return
            }
            val now = lastWatchdogTickMs
            TelemetryBlackbox.recordWatchdogTick(app, now)
            refreshDynamicImesIfNeeded(app, force = false)
            refreshDynamicOrgansIfNeeded(app, force = false)
            refreshDynamicGeminiHelpersIfNeeded(app, force = false)
            EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)
            val flipUntil = YumaoPrefs.silentFlipUntilWallMs(app)
            if (flipUntil > 0L && now >= flipUntil) {
                YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
                YumaoPrefs.resetConsecutiveLockHits(app)
            }

            if (!ownUiResumed && YumaoPrefs.a11yGuardEnabled(app)) {
                val activePkg = resolveTrueForegroundPackage(app)
                val prevFrontProtected = AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    latestFrontPackage,
                    now,
                    YumaoPrefs.blacklistPackages(app),
                )
                val activeIsHomeOrEmpty = activePkg.isNullOrEmpty() || activePkg in detectedHomes
                if (!activePkg.isNullOrEmpty() && activePkg != app.packageName && !(prevFrontProtected && activeIsHomeOrEmpty)) {
                    latestFrontPackage = activePkg
                }
                val frontNow = latestFrontPackage ?: ""
                val cameraProtectedNow = AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    frontNow,
                    now,
                    YumaoPrefs.blacklistPackages(app),
                )
                A11yUsageStopwatch.recordForegroundTick(app, frontNow, now)

                if (cameraProtectedNow) {
                    desktopEnteredWallMs = 0L
                    runOnMain {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        WindowOverlayGuard.dismissCapsule()
                    }
                    AnchorLiveSignalSensor.maybeToastGeminiCameraContention(app, frontNow, now)
                    (workerHandler ?: main).postDelayed(this, 2_000L)
                    return
                }

                // Accumulate AI unverified streak ONLY on real interactive Gemini apps (ignore gms popups)
                val inBreakPass = YumaoPrefs.activeBreakPkg(app).isNotBlank() && now < YumaoPrefs.tempUnfreezeUntilWallMs(app)
                val inL0Recovery = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
                    .evaluateRecoveryWindow(YumaoPrefs.l0RecoveryUntilWallMs(app), now).active
                val todayTickKey = YumaoDb.todayKey(now)
                val tickCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
                val curfewPolicyTick = YumaoPrefs.nightCurfewPolicy(app)
                val curfewStageTick = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                    hourOfDay = tickCal.get(java.util.Calendar.HOUR_OF_DAY),
                    minuteOfHour = tickCal.get(java.util.Calendar.MINUTE),
                    policy = curfewPolicyTick,
                    dayOfWeek = tickCal.get(java.util.Calendar.DAY_OF_WEEK),
                )
                if (latestLiveOnline) {
                    val prevCont = continuousLiveOnlineSec
                    continuousLiveOnlineSec = (prevCont + 2).coerceAtMost(3_600)
                    if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.shouldResetTextRoundOnLive(continuousLiveOnlineSec) &&
                        !io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.shouldResetTextRoundOnLive(prevCont)
                    ) {
                        YumaoPrefs.resetContinuousGeminiTextStreakSec(app)
                        YumaoPrefs.resetReplyWaitExtUsedInRound(app)
                    }
                } else {
                    continuousLiveOnlineSec = 0
                }
                if (frontNow in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES && !inBreakPass && !inL0Recovery) {
                    if (!latestLiveOnline) {
                        YumaoPrefs.addAiUnverifiedStreakSec(app, 2)
                        YumaoPrefs.addTodayGeminiTextUsedSec(app, 2)
                        YumaoPrefs.addContinuousGeminiTextStreakSec(app, 2)
                    } else if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.shouldResetTextRoundOnLive(continuousLiveOnlineSec)) {
                        YumaoPrefs.resetContinuousGeminiTextStreakSec(app)
                        YumaoPrefs.resetReplyWaitExtUsedInRound(app)
                    }
                    if (curfewStageTick == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.EVENING_WIND_DOWN) {
                        YumaoPrefs.addGeminiWindDownUsedSec(app, 2, todayTickKey)
                    } else if (curfewStageTick == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.NIGHT_HARD_CURFEW) {
                        YumaoPrefs.addGeminiCurfewUsedSec(app, 2, todayTickKey)
                    }
                }
                if (frontNow == "com.tencent.mm" &&
                    curfewStageTick == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.NIGHT_HARD_CURFEW
                ) {
                    YumaoPrefs.addWechatCurfewUsedSec(app, 2, todayTickKey)
                }

                if (checkSettingsAntiTamper(app, frontNow, now)) {
                    TelemetryBlackbox.recordEvent(app, "tamper_blocked")
                    runOnMain {
                        runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
                        runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                        WindowOverlayGuard.showHardInterceptOverlay(
                            context = app,
                            blockedPkg = frontNow,
                            appLabel = "系统设置",
                            reason = "防篡改拦截：非维护窗禁止强停或卸载语锚",
                        )
                    }
                } else {
                    scanLiveSignals(force = false)
                    evaluateAndEnforce(app, now, fromWatchdog = true)
                }
                tickV13TaintChatAndEscalation(app, now)
            } else {
                A11yUsageStopwatch.recordForegroundTick(app, if (ownUiResumed) app.packageName else (latestFrontPackage ?: ""), now)
                if (YumaoPrefs.a11yGuardEnabled(app)) {
                    tickV13TaintChatAndEscalation(app, now)
                }
            }
            val anyOwnUiNow = ownUiResumed ||
                sanctuaryResumed ||
                verificationOrQuizShowing ||
                LiveEnforcerGateActivity.isShowing
            val cameraProtectedAfter = AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                latestFrontPackage,
                now,
                YumaoPrefs.blacklistPackages(app),
            )
            if (anyOwnUiNow || cameraProtectedAfter) {
                runOnMain { WindowOverlayGuard.dismissCapsule() }
            } else if (YumaoPrefs.floatingCapsuleEnabled(app) &&
                !ProtectedAppPolicy.isCameraQrOrPermissionPackage(latestFrontPackage)
            ) {
                runOnMain { WindowOverlayGuard.showOrUpdateCapsule(app) }
            }
            (workerHandler ?: main).postDelayed(this, 2_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        watchdogAlive = true
        val app = applicationContext ?: this
        if (workerThread == null) {
            workerThread = HandlerThread("YumaoA11yWorker").apply {
                start()
                workerHandler = Handler(looper)
            }
        }
        (workerHandler ?: main).post {
            detectedHomes = resolveInstalledHomePackages(app)
            refreshDynamicImesIfNeeded(app, force = true)
            refreshDynamicOrgansIfNeeded(app, force = true)
            refreshDynamicGeminiHelpersIfNeeded(app, force = true)
        }
        AnchorLiveSignalSensor.ensureWatchers(app)
        AnchorGuardianService.startIfEnabled(app)
        if (ownUiResumed || sanctuaryResumed || verificationOrQuizShowing || LiveEnforcerGateActivity.isShowing) {
            WindowOverlayGuard.dismissCapsule()
        } else if (YumaoPrefs.floatingCapsuleEnabled(app) &&
            !ProtectedAppPolicy.isCameraQrOrPermissionPackage(latestFrontPackage)
        ) {
            WindowOverlayGuard.showOrUpdateCapsule(app)
        }
        workerHandler?.removeCallbacks(arbiterWatchdog)
        main.removeCallbacks(arbiterWatchdog)
        (workerHandler ?: main).postDelayed(arbiterWatchdog, 2_000L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val app = applicationContext ?: this
        val pkg = event?.packageName?.toString()?.trim().orEmpty()
        val evtType = event?.eventType ?: 0

        if (pkg == app.packageName && evtType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            geminiEntry.enter(pkg, emptySet(), false)
        }
        // V22.2 Ultra-fast U0 short-circuit: never scan signals, overlay, or binder IPC while user is typing in own screens
        if (ownUiResumed || sanctuaryResumed || verificationOrQuizShowing || pkg == app.packageName) {
            if (WindowOverlayGuard.isGuardLockShowing()) {
                WindowOverlayGuard.dismissGuardLockOverlays()
            }
            return
        }

        // Fast-drop non-Gemini TYPE_WINDOW_CONTENT_CHANGED & all IME events BEFORE any Binder IPC (kills Doubao typing lag!)
        if (isDynamicImePackage(pkg)) return
        if (evtType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            pkg !in ProtectedAppPolicy.GEMINI_PACKAGES
        ) {
            return
        }
        val nowWall = System.currentTimeMillis()
        if (evtType == AccessibilityEvent.TYPE_WINDOWS_CHANGED && pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) {
            if (WindowOverlayGuard.isGuardLockShowing()) return
            if (nowWall - lastWinChangedScanMs < 350L) return
            lastWinChangedScanMs = nowWall
        }

        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)
        refreshDynamicImesIfNeeded(app, force = false)

        // Ignore IME & SystemUI transient windows completely so they never spoof foreground or freeze typing
        val winType = runCatching { event?.source?.window?.type }.getOrNull()
        val isHardwareTransientWindow = winType == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
            winType == AccessibilityWindowInfo.TYPE_SYSTEM ||
            winType == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY ||
            winType == AccessibilityWindowInfo.TYPE_MAGNIFICATION_OVERLAY
        val isTransientPkg = pkg.isEmpty() ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg == "com.vivo.upslide" ||
            pkg == "com.vivo.floatingwindow" ||
            pkg == "com.vivo.smartmultiwindow"
        if (isHardwareTransientWindow) {
            return
        }

        if (!isHardwareTransientWindow && !isTransientPkg &&
            (evtType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || evtType == AccessibilityEvent.TYPE_WINDOWS_CHANGED)
        ) {
            val prevFront = latestFrontPackage
            latestFrontPackage = pkg
            if (ProtectedAppPolicy.isCameraQrOrPermissionPackage(pkg)) {
                desktopEnteredWallMs = 0L
                runOnMain {
                    WindowOverlayGuard.dismissGuardLockOverlays()
                    WindowOverlayGuard.dismissCapsule()
                }
                AnchorLiveSignalSensor.maybeToastGeminiCameraContention(app, pkg, nowWall)
                return
            }
            if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(pkg, nowWall, YumaoPrefs.blacklistPackages(app))) {
                desktopEnteredWallMs = 0L
                runOnMain {
                    WindowOverlayGuard.dismissGuardLockOverlays()
                    WindowOverlayGuard.dismissCapsule()
                }
                return
            }

            // Entering Gemini or its launcher/voice assistant -> auto-arm 25s connecting runway (rate-limited 3m) & optional brief auto-fill
            if (geminiEntry.enter(pkg, detectedGeminiHelperPackages, latestLiveOnline)) {
                if (nowWall - lastPassiveGeminiConnectArmMs >= 180_000L) {
                    lastPassiveGeminiConnectArmMs = nowWall
                    YumaoPrefs.armConnectingProtectWindow(app, 25)
                }
            }
            if (pkg in ProtectedAppPolicy.GEMINI_PACKAGES && prevFront !in ProtectedAppPolicy.GEMINI_PACKAGES) {
                main.postDelayed({ tryAutoFillPendingGeminiBrief(app) }, 900L)
            }

            // Exiting Gemini -> force synchronous harvest first, then show confirm sheet if switching away to another app
            // (If returning to FishAnchor itself, MainActivity.onResume() renders the Harvest Preview Card directly!)
            if (prevFront in ProtectedAppPolicy.GEMINI_PACKAGES && pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) {
                scanGeminiOutputForDispatchOrder(app, force = true)
                if (pkg != app.packageName) {
                    val pending = pendingHarvestedOrder
                    if (pending != null && pending.hashSignature() != YumaoPrefs.lastHarvestedOrderHash(app)) {
                        WindowOverlayGuard.showHarvestConfirmOverlay(app, pending)
                    }
                }
            }
        }

        // Throttled live scan + Gemini response auto-harvester ONLY when Gemini is active
        scanLiveSignals(force = false)
        if (latestFrontPackage in ProtectedAppPolicy.GEMINI_PACKAGES) {
            scanGeminiOutputForDispatchOrder(app, force = false)
        }

        if (ownUiResumed || sanctuaryResumed || verificationOrQuizShowing || LiveEnforcerGateActivity.isShowing) {
            WindowOverlayGuard.dismissCapsule()
        } else if (YumaoPrefs.floatingCapsuleEnabled(app) &&
            !ProtectedAppPolicy.isCameraQrOrPermissionPackage(latestFrontPackage)
        ) {
            WindowOverlayGuard.showOrUpdateCapsule(app)
        }

        if (!YumaoPrefs.a11yGuardEnabled(app)) return
        if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActiveBackpressureEngine.isSettingsTamperPackage(pkg) &&
            (nowWall - lastInstantTamperCheckMs) >= 350L
        ) {
            lastInstantTamperCheckMs = nowWall
            if (checkSettingsAntiTamper(app, pkg, nowWall)) {
                TelemetryBlackbox.recordEvent(app, "tamper_blocked_instant")
                runOnMain {
                    runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
                    runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                    WindowOverlayGuard.showHardInterceptOverlay(
                        context = app,
                        blockedPkg = pkg,
                        appLabel = "防卸载/自启动保护",
                        reason = "防篡改即时拦截：非维护窗禁止停用无障碍、关闭自启动或卸载语锚",
                    )
                }
                return
            }
        }
        val wh = workerHandler
        if (wh != null) {
            wh.post { evaluateAndEnforce(app, nowWall, fromWatchdog = false) }
        } else {
            evaluateAndEnforce(app, nowWall, fromWatchdog = false)
        }
    }

    private fun evaluateAndEnforce(app: Context, nowWall: Long, fromWatchdog: Boolean) {
        if (ownUiResumed || sanctuaryResumed || verificationOrQuizShowing) {
            if (WindowOverlayGuard.isGuardLockShowing()) {
                WindowOverlayGuard.dismissGuardLockOverlays()
            }
            return
        }
        val front = latestFrontPackage ?: resolveTrueForegroundPackage(app) ?: return
        val cameraProtectedNow = AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
            front,
            nowWall,
            YumaoPrefs.blacklistPackages(app),
        )
        if (cameraProtectedNow) {
            desktopEnteredWallMs = 0L
            runOnMain {
                WindowOverlayGuard.dismissGuardLockOverlays()
                WindowOverlayGuard.dismissCapsule()
            }
            return
        }

        if (!fromWatchdog && (nowWall - lastArbiterEvalMs) < 220L && WindowOverlayGuard.isGuardLockShowing()) {
            return
        }
        lastArbiterEvalMs = nowWall

        val (hw, liveEval) = GeminiLiveProbe.resolveLiveEvaluationSync(app, front, nowWall)
        val rawLiveOn = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera ||
            latestGuidedVisionOverlay || latestGeminiFullscreenLiveUi
        latestLiveOnline = rawLiveOn
        latestGeminiInTextOnlyMode = (front in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES) && !rawLiveOn
        latestLiveFrameworkState = liveEval.state
        latestLiveYieldReason = liveEval.yieldReason

        val dayPhase = GeminiLiveProbe.resolveCurrentDayPhase(app, nowWall)
        val wartime = YumaoPrefs.isForceStudyOverrideActive(app, nowWall)

        // Track hardware Live active -> offline transition & real 90s heartbeat cycle
        if (rawLiveOn) {
            val prevHb = YumaoPrefs.lastLiveHeartbeatWallMs(app)
            if (prevHb <= 0L || (nowWall - prevHb) >= 90_000L) {
                YumaoPrefs.setLastLiveHeartbeatWallMs(app, nowWall)
            }
            prevHwLiveOnlineForStrikes = true
            firstOfflineWallMs = 0L
            latestOfflineSinceWallMs = 0L
            if (YumaoPrefs.liveCooldownUntilWallMs(app) > 0L) {
                YumaoPrefs.setLiveCooldownUntilWallMs(app, 0L)
            }
        } else {
            if (firstOfflineWallMs == 0L) {
                firstOfflineWallMs = nowWall
                latestOfflineSinceWallMs = nowWall
            } else if (latestOfflineSinceWallMs <= 0L && firstOfflineWallMs > 0L) {
                latestOfflineSinceWallMs = firstOfflineWallMs
            }
            val justDropped = prevHwLiveOnlineForStrikes
            prevHwLiveOnlineForStrikes = false
            val inLegalYield = hw.inPhoneCall ||
                liveEval.state == LiveFrameworkState.MEDIA_MUTUAL_YIELD ||
                YumaoPrefs.tempUnfreezeUntilWallMs(app) > nowWall ||
                YumaoPrefs.manualYieldUntilWallMs(app) > nowWall ||
                nowWall < YumaoPrefs.connectingProtectUntilWallMs(app) ||
                (!wartime && (dayPhase == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.BEDTIME_SHIELD ||
                    dayPhase == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.MIDDAY_BUFFER))
            if (justDropped) {
                val pmScreen = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactiveNow = pmScreen?.isInteractive ?: true
                val unlockAt = AnchorGuardianService.lastUnlockWallMs
                val recentUnlockSec = if (unlockAt > 0L && nowWall >= unlockAt) {
                    ((nowWall - unlockAt) / 1000L).toInt()
                } else -1
                val netDropAt = AnchorGuardianService.lastVpnOrNetDropWallMs
                val recentNetDrop = netDropAt > 0L && (nowWall - netDropAt) in 0L..12_000L
                val (shouldPenalize, causeCode) = LivePresenceEnforcerEngine.classifyDropReason(
                    inLegalYield = inLegalYield,
                    screenInteractive = interactiveNow,
                    recentUnlockSec = recentUnlockSec,
                    recentNetworkOrVpnDrop = recentNetDrop,
                    pausedNotifResumable = AnchorLiveNotifListener.pausedResumeAvailable,
                )
                TelemetryBlackbox.recordTrace(app, "live", "live_drop", causeCode)
                if (causeCode == "vpn_or_net_drop" && interactiveNow) {
                    runOnMain {
                        android.widget.Toast.makeText(
                            app,
                            "⚠️ 检测到网络/VPN 波动导致 Live 断线（免罚扣）",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                }
                if (shouldPenalize && YumaoPrefs.strictLiveGuardEnabled(app)) {
                    val strike = LivePresenceEnforcerEngine.recordManualClose(
                        existingTimestamps = YumaoPrefs.liveManualCloseTimestamps(app),
                        nowMs = nowWall,
                    )
                    YumaoPrefs.setLiveManualCloseTimestamps(app, strike.updatedTimestamps)
                    if (strike.bankPenaltyMin > 0) {
                        YumaoPrefs.addBreakBankMinutes(app, -strike.bankPenaltyMin)
                    }
                    if (strike.triggerCooldownSec > 0) {
                        YumaoPrefs.setLiveCooldownUntilWallMs(app, nowWall + strike.triggerCooldownSec * 1000L)
                    }
                    if (strike.geminiAuditLine.isNotBlank()) {
                        YumaoPrefs.setLastLiveAuditBriefNote(app, strike.geminiAuditLine)
                        YumaoDb.get(app).saveMemory(
                            kind = "system_audit",
                            title = "⚠️ 手动关断 Gemini Live（10m 内第 ${strike.recentManualKills} 次）",
                            content = strike.geminiAuditLine,
                        )
                    }
                }
            }
        }

        val focusRunning = YumaoPrefs.microBlockEndWallMs(app) > nowWall
        val anyOwnUiActive = ownUiResumed || sanctuaryResumed ||
            front == app.packageName ||
            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing ||
            LiveEnforcerGateActivity.isShowing
        val lockDec = EntertainmentFreezeController.evaluateCurrentDefensiveLock(app)
        val defensiveLockNow = lockDec.shouldKeepLocked
        val sanctuaryMode = YumaoPrefs.sanctuaryMode(app)
        val sanctuaryPaused = YumaoPrefs.isSanctuaryTrialPaused(app, nowWall)
        val mandatoryPending = YumaoPrefs.mandatoryTakeoverPending(app)
        val escStage = YumaoPrefs.escalationStage(app)
        val frontInBlacklist = front in YumaoPrefs.blacklistPackages(app)
        val isHomeLauncherNow = front in detectedHomes ||
            (front.lowercase().contains("launcher") && front != app.packageName)
        val isSystemCoreOrPhone = !isHomeLauncherNow &&
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine.isConstitutionalPackage(
                pkg = front,
                ownPackage = app.packageName,
                detectedHomePackages = emptySet(),
                extraSafePackages = YumaoPrefs.extraSafePackages(app),
                dynamicImePackages = detectedImePackages,
                dynamicOrganPackages = detectedOrganPackages,
            )
        if (isHomeLauncherNow && !anyOwnUiActive) {
            if (desktopEnteredWallMs == 0L) desktopEnteredWallMs = nowWall
        } else {
            desktopEnteredWallMs = 0L
        }
        val desktopDwellMs = if (desktopEnteredWallMs > 0L && nowWall > desktopEnteredWallMs) nowWall - desktopEnteredWallMs else 0L

        val isGeminiOrHelperNow = front in ProtectedAppPolicy.GEMINI_PACKAGES ||
            ProtectedAppPolicy.isGeminiOrHelperPackage(front, detectedGeminiHelperPackages)
        val isStudyOrExtraNow = front in YumaoPrefs.studyToolPackages(app) ||
            front in YumaoPrefs.extraSafePackages(app)
        val isUtilityNow = front in YumaoPrefs.lifeUtilityPackages(app)
        val activeBreakPkgNow = YumaoPrefs.activeBreakPkg(app)
        val restDayActive = YumaoPrefs.isSyncedRestDayActiveToday(app, nowWall)
        val activePassValidNow = restDayActive ||
            ((activeBreakPkgNow == front || activeBreakPkgNow == "*") && nowWall < YumaoPrefs.tempUnfreezeUntilWallMs(app))

        val offlineSecNow = if (!rawLiveOn && firstOfflineWallMs > 0L && nowWall >= firstOfflineWallMs) {
            ((nowWall - firstOfflineWallMs) / 1000L).toInt()
        } else 0
        val enforcerCfg = LiveEnforcerConfig(
            enabled = YumaoPrefs.strictLiveGuardEnabled(app) && YumaoPrefs.companionEnforced(app),
            graceSec = YumaoPrefs.liveGateGraceSec(app),
            enforceOverWeChat = YumaoPrefs.liveGuardEnforceWeChat(app),
            enforceOverStudy = YumaoPrefs.liveGuardEnforceStudy(app),
        )
        val liveGateDec = LivePresenceEnforcerEngine.evaluateLiveGate(
            LiveGateContext(
                frontPackage = front,
                ownPackage = app.packageName,
                ownUiResumed = anyOwnUiActive,
                gateActivityActive = LiveEnforcerGateActivity.isShowing,
                config = enforcerCfg,
                liveHardwareOnline = rawLiveOn,
                offlineSec = offlineSecNow,
                connectingProtectActive = nowWall < YumaoPrefs.connectingProtectUntilWallMs(app),
                textBriefGraceActive = nowWall < YumaoPrefs.textBriefGraceUntilWallMs(app),
                inPhoneCall = hw.inPhoneCall,
                authorizedStudyMediaPlaying = liveEval.state == LiveFrameworkState.MEDIA_MUTUAL_YIELD,
                mediaPausedAtMs = AnchorLiveSignalSensor.mediaPausedAtMs(),
                activePassValid = activePassValidNow,
                manualYieldValid = nowWall < YumaoPrefs.manualYieldUntilWallMs(app),
                dayPhase = dayPhase,
                wartimeOverrideActive = wartime,
                isStudyPackage = front in YumaoPrefs.studyToolPackages(app),
                isGeminiHelperPackage = ProtectedAppPolicy.isGeminiOrHelperPackage(front, detectedGeminiHelperPackages),
                strikesIn10m = YumaoPrefs.liveManualCloseTimestamps(app).count { it >= nowWall - 600_000L },
                cooldownUntilWallMs = YumaoPrefs.liveCooldownUntilWallMs(app),
                nowMs = nowWall,
                cameraHardwareInUse = cameraProtectedNow,
            ),
        )

        val ignoredForHop = detectedHomes + ProtectedAppPolicy.GEMINI_PACKAGES + detectedImePackages +
            setOf(app.packageName, "com.android.systemui", "android")
        val (hopped, hopCount) = if (fromWatchdog || ProtectedAppPolicy.isCameraQrOrPermissionPackage(front)) {
            false to 0
        } else {
            hoppingDetector.recordForeground(front, ignoredForHop, nowWall)
        }

        val attemptMap = YumaoPrefs.frictionAttemptHistoryMap(app)
        val recentPkgAttempts = attemptMap[front]?.count { it >= nowWall - 15 * 60_000L } ?: 0
        val isUnclassifiedNow = !isSystemCoreOrPhone && !isHomeLauncherNow && !isGeminiOrHelperNow &&
            !isStudyOrExtraNow && !isUtilityNow && !frontInBlacklist && !isDynamicImePackage(front)
        val allowFriction = YumaoPrefs.progressiveFrictionEnabled(app) && (isUtilityNow || isUnclassifiedNow)
        val todayKey = YumaoDb.todayKey(nowWall)
        val inL0RecoveryNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
            .evaluateRecoveryWindow(YumaoPrefs.l0RecoveryUntilWallMs(app), nowWall).active
        val inSleepOrMidday = dayPhase == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.BEDTIME_SHIELD ||
            dayPhase == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.MIDDAY_BUFFER
        val aiValveDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AiDriftValveEngine.evaluate(
            aiUnverifiedStreakSec = YumaoPrefs.aiUnverifiedStreakSec(app),
            enabled = YumaoPrefs.aiDriftValveEnabled(app),
            inBreakPass = activePassValidNow || (YumaoPrefs.activeBreakPkg(app).isNotBlank() && nowWall < YumaoPrefs.tempUnfreezeUntilWallMs(app)),
            inBedtimeOrMidday = inSleepOrMidday,
            inL0Recovery = inL0RecoveryNow,
            lastResolvedWallMs = YumaoPrefs.lastAiValveResolvedWallMs(app),
            nowWallMs = nowWall,
            extensionsUsedToday = YumaoPrefs.aiValveExtensionsUsedToday(app, todayKey),
            rescueGraceActive = nowWall < YumaoPrefs.geminiRescueGraceUntilMs(app),
        )
        val calNow = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowWall }
        val hourNow = calNow.get(java.util.Calendar.HOUR_OF_DAY)
        val minNow = calNow.get(java.util.Calendar.MINUTE)
        val dayOfWeekNow = calNow.get(java.util.Calendar.DAY_OF_WEEK)
        val curfewPolicy = YumaoPrefs.nightCurfewPolicy(app)
        val policyEarly = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(app)
        val dayModeEarly = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, nowWall)
        val curfewStage = when {
            dayModeEarly.isNightCurfewWindow -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.NIGHT_HARD_CURFEW
            !dayModeEarly.isCurfewExemptNight &&
                dayModeEarly.minuteOfDay >= policyEarly.dayModeTruth.windDownStartMin &&
                dayModeEarly.minuteOfDay < policyEarly.dayModeTruth.hardCurfewStartMin ->
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.EVENING_WIND_DOWN
            else -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.DAYTIME
        }
        val weekendNightExemptNow = dayModeEarly.isCurfewExemptNight
        val geminiGov = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateGeminiGovernance(
            curfewStage = curfewStage,
            policy = curfewPolicy,
            daytimeContinuousStreakSec = YumaoPrefs.aiUnverifiedStreakSec(app),
            geminiWindDownUsedSec = YumaoPrefs.geminiWindDownUsedSec(app, todayKey),
            geminiCurfewUsedSec = YumaoPrefs.geminiCurfewUsedSec(app, todayKey),
            lastValveResolvedWallMs = YumaoPrefs.lastAiValveResolvedWallMs(app),
            rescueGraceUntilWallMs = YumaoPrefs.geminiRescueGraceUntilMs(app),
            nowWallMs = nowWall,
            valveEnabled = YumaoPrefs.aiDriftValveEnabled(app),
        )
        val tier2Verdict = if (isUtilityNow || isUnclassifiedNow) {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
                curfewStage = curfewStage,
                isBlacklist = frontInBlacklist,
                isUtility = isUtilityNow,
                requestKind = if (curfewStage == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.EVENING_WIND_DOWN) "friction_errand" else "quiz_pass",
                freePassesUsedToday = YumaoPrefs.todayTier2PassCount(app, todayKey),
                windDownPassesUsedToday = YumaoPrefs.todayWindDownErrandCount(app, todayKey),
                sameAppLastPassEndMs = YumaoPrefs.lastTier2AppPassEndMs(app, front),
                nowMs = nowWall,
            )
        } else null
        val isHardCurfewSurvival = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine
            .isHardCurfewSurvivalEssential(front, app.packageName, detectedImePackages) ||
            (YumaoPrefs.systemToolsAlwaysExempt(app) && !isHomeLauncherNow && front in detectedOrganPackages) ||
            (front == "com.tencent.mm" && (!curfewPolicy.lockWeChatInHardCurfew || YumaoPrefs.wechatCurfewUsedSec(app, todayKey) < 5 * 60)) ||
            (isGeminiOrHelperNow && !geminiGov.curfewBlocked)
        val ownTransitionGrace = nowWall < ownAppTransitionGraceUntilMs
        val doneSlotsToday = ArbiterRuntimeCache.getTodayVerificationTriple(app).first
        val textQuota = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.evaluateTextModeGate(
            todayLiveSec = YumaoPrefs.todayLiveOnlineSec(app),
            todayGeminiTextUsedSec = YumaoPrefs.todayGeminiTextUsedSec(app),
            verifiedSlotsToday = doneSlotsToday,
            ratioLiveToText = YumaoPrefs.geminiLiveToTextRatio(app),
            enabled = YumaoPrefs.geminiTextQuotaGuardEnabled(app),
        )
        val inTextQuotaGrace = nowWall < YumaoPrefs.textBriefGraceUntilWallMs(app) ||
            nowWall < YumaoPrefs.connectingProtectUntilWallMs(app)
        val draftBaton = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.evaluateDraftToLiveBaton(
            liveOnline = rawLiveOn,
            continuousTextStreakSec = YumaoPrefs.continuousGeminiTextStreakSec(app),
            enabled = YumaoPrefs.geminiTextQuotaGuardEnabled(app),
        )
        if (latestGeminiInTextOnlyMode && draftBaton.shouldSoftNudge && !inTextQuotaGrace &&
            nowWall - YumaoPrefs.lastDraftSoftNudgeWallMs(app) >= 5 * 60_000L
        ) {
            YumaoPrefs.setLastDraftSoftNudgeWallMs(app, nowWall)
            TelemetryBlackbox.recordEvent(app, "gemini_draft_soft_handoff_nudge")
            if (YumaoPrefs.headsetPrivateCoachEnabled(app)) {
                YumaoVoiceSpeaker.speakPrivateHeadsetCoach(
                    app,
                    "文字备稿快满 4 分钟，发完这一句直接点 Live 开口练。",
                    forceSpeakerIfStrict = false,
                )
            }
            runOnMain {
                android.widget.Toast.makeText(app, draftBaton.actionHint, android.widget.Toast.LENGTH_LONG).show()
            }
        }
        val geminiTextQuotaBlockedNow = latestGeminiInTextOnlyMode &&
            (textQuota.blocked || draftBaton.shouldForceLiveHandoff) &&
            !inTextQuotaGrace
        val quotaRatio = YumaoPrefs.geminiLiveToTextRatio(app)
        val quotaSummary = if (draftBaton.shouldForceLiveHandoff) {
            "${draftBaton.headline}（文字已用 ${textQuota.todayGeminiTextUsedSec / 60}m / 限额 ${textQuota.earnedTextSec / 60}m）"
        } else {
            "Gemini 文字配额已用 ${textQuota.todayGeminiTextUsedSec / 60}m / 限额 ${textQuota.earnedTextSec / 60}m（Live ${quotaRatio}:1）"
        }
        val logicalDayNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(nowWall)
        val morningRitualDoneNow = YumaoPrefs.morningRitualDoneLogicalDay(app) == logicalDayNow
        val morningGateDue = YumaoPrefs.morningThinkingGateEnabled(app) &&
            !morningRitualDoneNow &&
            hourNow in 6..21 &&
            curfewStage == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.DAYTIME &&
            YumaoPrefs.todayThinkingGymDoneCount(app, todayKey) == 0 &&
            doneSlotsToday == 0 &&
            !inSleepOrMidday &&
            sanctuaryMode != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF
        val solitudeDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine.evaluateSolitudeDrift(
            hourOfDay = hourNow,
            lastProgressWallMs = YumaoPrefs.lastProductiveProgressWallMs(app),
            nowWallMs = nowWall,
            activeSliceRunning = focusRunning,
            inBreakPass = activePassValidNow,
            inL0Recovery = inL0RecoveryNow,
            isDriftingOnDesktopOrGrey = isHomeLauncherNow || isUtilityNow || isUnclassifiedNow,
            breakpoint = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine.decodeBreakpoint(YumaoPrefs.lastBreakpointJson(app)),
        )

        val policyV2612 = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(app)
        val dayModeV2612 = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, nowWall)
        val blSetNow = YumaoPrefs.blacklistPackages(app).toSet()
        val pkgUsedTodaySec = maxOf(
            A11yUsageStopwatch.getTodaySecondsForPkg(app, front, nowWall),
            0,
        )
        val entTotalTodaySec = A11yUsageStopwatch.getTodayTotalEntertainmentSec(app, blSetNow, nowWall)
        val rolling10mEntHopSec = A11yUsageStopwatch.getRolling10mEntertainmentHopSec(nowWall)
        val threeTierDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockEngine.evaluate(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockInput(
                frontPackage = front,
                ownPackage = app.packageName,
                ownUiResumed = anyOwnUiActive,
                cameraHardwareInUse = cameraProtectedNow,
                isImeOrSystemEssential = isDynamicImePackage(front) || isSystemCoreOrPhone,
                isHomeLauncher = isHomeLauncherNow,
                isStudyOrExtraSafe = isStudyOrExtraNow || isGeminiOrHelperNow,
                isBufferUtility = isUtilityNow,
                isEntertainmentBlacklist = frontInBlacklist,
                dayMode = dayModeV2612,
                policy = policyV2612,
                pkgUsedTodaySec = pkgUsedTodaySec,
                entTotalTodaySec = entTotalTodaySec,
                rolling10mEntHopSec = rolling10mEntHopSec,
                activePassPkg = activeBreakPkgNow,
                activePassUntilMs = YumaoPrefs.tempUnfreezeUntilWallMs(app),
                bufferPassesUsedToday = YumaoPrefs.todayTier2PassCount(app, YumaoDb.todayKey(nowWall)),
                sameAppLastPassEndMs = YumaoPrefs.lastTier2AppPassEndMs(app, front),
                globalRedeemCooldownUntilMs = YumaoPrefs.globalRedeemCooldownUntilWallMs(app),
                isRestOrPaused = (sanctuaryMode == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) ||
                    sanctuaryPaused || restDayActive || ownTransitionGrace || anyOwnUiActive || cameraProtectedNow,
                nowMs = nowWall,
            ),
        )
        // V26.13.1: ONLY hard-kick entertainment blacklist apps when guard is actively enforced (never non-blacklist / rest day / own UI / pass active).
        val allowHardKickShortcut = frontInBlacklist &&
            !activePassValidNow &&
            sanctuaryMode != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF &&
            !sanctuaryPaused &&
            !restDayActive &&
            !ownTransitionGrace &&
            !anyOwnUiActive &&
            !cameraProtectedNow
        if (allowHardKickShortcut && (
                threeTierDec.kind == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierDecisionKind.HARD_BLOCK_CAP_EXCEEDED ||
                    threeTierDec.kind == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierDecisionKind.HARD_BLOCK_HOP_BYPASS ||
                    threeTierDec.kind == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierDecisionKind.HARD_BLOCK_COOLDOWN
                )
        ) {
            if (nowWall - lastGateLaunchWallMs >= 1_000L) {
                lastGateLaunchWallMs = nowWall
                val blockedLabel = resolveLabel(app, front)
                SelfDiagnosticCollector.record(
                    app,
                    category = "lock_bypass",
                    source = threeTierDec.kind.name,
                    detail = mapOf("pkg" to front, "entTodaySec" to entTotalTodaySec, "hop10mSec" to rolling10mEntHopSec),
                )
                runOnMain {
                    runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                    if (WindowOverlayGuard.canRenderOverlay(app)) {
                        WindowOverlayGuard.showHardInterceptOverlay(
                            context = app,
                            blockedPkg = front,
                            appLabel = blockedLabel,
                            reason = threeTierDec.reason,
                        )
                    } else {
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchPortalPullback(
                            context = app,
                            blockedPkg = front,
                            reason = threeTierDec.reason,
                        )
                    }
                }
            }
            return
        }

        val unified = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPopupPolicyEngine.evaluate(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyInput(
                frontPackage = front,
                ownAppPackage = app.packageName,
                ownUiResumed = ownUiResumed,
                sanctuaryResumed = sanctuaryResumed || io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing,
                verificationOrQuizShowing = verificationOrQuizShowing,
                isImePackage = isDynamicImePackage(front),
                isSystemEssential = isSystemCoreOrPhone,
                isHomeLauncher = isHomeLauncherNow,
                isGeminiOrHelper = isGeminiOrHelperNow,
                isStudyOrExtraSafe = isStudyOrExtraNow,
                isTier2Utility = if (allowFriction) isUtilityNow else false,
                isBlacklist = frontInBlacklist,
                isUnclassified = if (allowFriction) isUnclassifiedNow else false,
                activePassValid = activePassValidNow,
                anyActiveBreakPass = restDayActive || YumaoPrefs.activeBreakPkg(app).let { bp ->
                    (bp == "*" || bp == "com.yumao.companion_pause") && nowWall < YumaoPrefs.tempUnfreezeUntilWallMs(app)
                },
                sanctuaryMode = sanctuaryMode,
                sanctuaryTrialPaused = sanctuaryPaused,
                desktopReclaimEnabled = YumaoPrefs.desktopReclaimEnabled(app),
                desktopDwellMs = desktopDwellMs,
                mandatoryTakeoverPending = mandatoryPending,
                escalationStage = escStage,
                defensiveLockActive = defensiveLockNow || (dayPhase == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.BEDTIME_SHIELD && !weekendNightExemptNow),
                focusSliceRunning = focusRunning,
                wartimeActive = wartime,
                liveRequiredMissing = !rawLiveOn && YumaoPrefs.companionEnforced(app),
                liveOfflineSec = offlineSecNow,
                liveGraceSec = YumaoPrefs.liveGateGraceSec(app),
                liveGateShouldTrigger = liveGateDec.shouldShowGate,
                hoppingDetected = hopped,
                recentAppAttempts = recentPkgAttempts,
                aiLandingValveDue = aiValveDec.shouldTrigger || geminiGov.triggerAiLandingValve,
                morningThinkingGateRequired = morningGateDue,
                solitudeBreakpointDue = solitudeDec.shouldWake,
                inL0RecoveryWindow = inL0RecoveryNow,
                ownAppTransitionGrace = ownTransitionGrace,
                nightCurfewStage = curfewStage,
                isHardCurfewSurvivalEssential = isHardCurfewSurvival,
                geminiCurfewBlocked = geminiGov.curfewBlocked,
                tier2BudgetExhausted = tier2Verdict?.allowed == false,
                eveningAlwaysGuardBlacklist = !dayModeV2612.isWeekend && !restDayActive,
                geminiTextQuotaBlocked = geminiTextQuotaBlockedNow,
                geminiLiveCurrentlyActive = rawLiveOn,
                geminiTextQuotaSummary = quotaSummary,
                cameraHardwareInUse = cameraProtectedNow,
            ),
        )

        when (unified.action) {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SUPPRESS_OWN_UI -> {
                runOnMain {
                    if (WindowOverlayGuard.isGuardLockShowing()) {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.ALLOW_CONSTITUTIONAL -> {
                if (WindowOverlayGuard.isGuardLockShowing() &&
                    !WindowOverlayGuard.isStickyGuardActive() &&
                    !isHomeLauncherNow &&
                    !WindowOverlayGuard.isWithinGuardDwellWindow(nowWall)
                ) {
                    runOnMain { WindowOverlayGuard.dismissGuardLockOverlays() }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_AI_LANDING_VALVE -> {
                if (nowWall - lastGateLaunchWallMs >= 3_000L &&
                    !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing &&
                    !LiveEnforcerGateActivity.isShowing
                ) {
                    lastGateLaunchWallMs = nowWall
                    runCatching { scanGeminiOutputForDispatchOrder(app, force = true) }
                    TelemetryBlackbox.recordEvent(app, if (geminiTextQuotaBlockedNow) "gemini_text_quota_blocked" else "ai_landing_valve_triggered")
                    TelemetryBlackbox.recordTrace(app, "policy", if (geminiTextQuotaBlockedNow) "ai_quota_hard_gate" else "ai_landing_valve", front)
                    if (geminiTextQuotaBlockedNow && !rawLiveOn && YumaoPrefs.strictLiveGuardEnabled(app) && YumaoPrefs.companionEnforced(app)) {
                        runOnMain {
                            WindowOverlayGuard.dismissGuardLockOverlays()
                            LiveEnforcerGateActivity.launchLiveRequired(
                                context = app,
                                reason = unified.reason,
                                offlineSec = offlineSecNow.coerceAtLeast(1),
                                strikesIn10m = liveGateDec.strikesIn10m,
                                cooldownSec = liveGateDec.cooldownRemainingSec,
                            )
                        }
                    } else {
                        runOnMain {
                            WindowOverlayGuard.dismissGuardLockOverlays()
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                                context = app,
                                cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.AI_LANDING_VALVE.code,
                                reason = if (geminiTextQuotaBlockedNow || geminiGov.curfewBlocked) unified.reason else aiValveDec.reason,
                            )
                        }
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_MORNING_THINKING_GATE -> {
                if (nowWall - lastGateLaunchWallMs >= 2_500L && !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing) {
                    lastGateLaunchWallMs = nowWall
                    val morningCfg = YumaoPrefs.morningRitualConfig(app).normalized()
                    val morningDue = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningMetacognitionEngine.evaluateDue(
                        hourOfDay = hourNow,
                        minuteOfHour = minNow,
                        doneToday = morningRitualDoneNow,
                        lastPromptWallMs = 0L,
                        nowWallMs = nowWall,
                        config = morningCfg,
                    )
                    if (morningDue.dueNow) {
                        TelemetryBlackbox.recordEvent(app, "morning_ritual_gate_redirect")
                        runOnMain {
                            WindowOverlayGuard.dismissGuardLockOverlays()
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MorningRitualActivity.launch(app)
                        }
                    } else {
                        TelemetryBlackbox.recordEvent(app, "morning_thinking_gate_triggered")
                        runOnMain {
                            WindowOverlayGuard.dismissGuardLockOverlays()
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                                context = app,
                                cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.COGNITIVE_WARMUP.code,
                                reason = unified.reason,
                            )
                        }
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_SOLITUDE_BREAKPOINT -> {
                if (nowWall - lastGateLaunchWallMs >= 5_000L && !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing) {
                    lastGateLaunchWallMs = nowWall
                    YumaoPrefs.setLastProductiveProgressWallMs(app, nowWall)
                    TelemetryBlackbox.recordEvent(app, "solitude_breakpoint_wake")
                    runOnMain {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                            context = app,
                            cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.WHEEL_IGNITE.code,
                            reason = solitudeDec.promptLine,
                        )
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_MANDATORY_TAKEOVER -> {
                if (nowWall - lastGateLaunchWallMs >= 1_400L) {
                    lastGateLaunchWallMs = nowWall
                    runOnMain {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchMandatoryTakeover(
                            context = app,
                            stageLevel = escStage.coerceAtLeast(1),
                            reason = unified.reason,
                        )
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_LIVE_PULLBACK -> {
                if (nowWall - lastGateLaunchWallMs >= 1_600L &&
                    !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing &&
                    !LiveEnforcerGateActivity.isShowing
                ) {
                    lastGateLaunchWallMs = nowWall
                    TelemetryBlackbox.recordEvent(app, "policy_live_pullback")
                    TelemetryBlackbox.recordTrace(app, "policy", "live_pullback", "$front (${offlineSecNow}s)")
                    val hardLiveRequired = YumaoPrefs.strictLiveGuardEnabled(app) &&
                        YumaoPrefs.companionEnforced(app) &&
                        !rawLiveOn &&
                        (isGeminiOrHelperNow || liveGateDec.cooldownRemainingSec > 0 || offlineSecNow >= 15)
                    runOnMain {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        if (hardLiveRequired) {
                            LiveEnforcerGateActivity.launchLiveRequired(
                                context = app,
                                reason = liveGateDec.reason,
                                offlineSec = offlineSecNow.coerceAtLeast(1),
                                strikesIn10m = liveGateDec.strikesIn10m,
                                cooldownSec = liveGateDec.cooldownRemainingSec,
                            )
                        } else {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchLivePullback(
                                context = app,
                                reason = liveGateDec.reason,
                                offlineSec = liveGateDec.offlineSec,
                            )
                        }
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_DESKTOP_RECLAIM -> {
                if (nowWall - lastGateLaunchWallMs >= 2_000L && !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing) {
                    lastGateLaunchWallMs = nowWall
                    desktopEnteredWallMs = 0L
                    TelemetryBlackbox.recordEvent(app, "policy_desktop_reclaim")
                    runOnMain {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchDesktopReclaim(
                            context = app,
                            reason = unified.reason,
                        )
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_BLACKLIST_PULLBACK -> {
                val blockedLabel = resolveLabel(app, front)
                if (nowWall - lastGateLaunchWallMs >= 1_400L) {
                    lastGateLaunchWallMs = nowWall
                    TelemetryBlackbox.recordEvent(app, "policy_blacklist_pullback")
                    TelemetryBlackbox.recordTrace(app, "policy", "blacklist_pullback", blockedLabel)
                    YumaoVoiceSpeaker.speakAcousticToGeminiLive(
                        app,
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind.DRIFT_ESCAPE,
                        YumaoPrefs.pinnedFocusAnchor12(app),
                        blockedLabel,
                    )
                    runOnMain {
                        if (unified.shouldKickHomeFirst) {
                            runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                        }
                        if (WindowOverlayGuard.canRenderOverlay(app)) {
                            WindowOverlayGuard.showHardInterceptOverlay(
                                context = app,
                                blockedPkg = front,
                                appLabel = blockedLabel,
                                reason = unified.reason,
                            )
                        } else {
                            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchPortalPullback(
                                context = app,
                                blockedPkg = front,
                                reason = unified.reason,
                            )
                        }
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.PROGRESSIVE_FRICTION_GATE -> {
                if (WindowOverlayGuard.isGuardLockShowing() && lastFrictionShownPkg == front && (nowWall - lastFrictionShownAtMs) < 3_000L) {
                    return
                }
                if (lastFrictionShownPkg == front && (nowWall - lastFrictionShownAtMs) < 3_500L) {
                    return
                }
                lastFrictionShownPkg = front
                lastFrictionShownAtMs = nowWall
                TelemetryBlackbox.recordEvent(app, "policy_friction_shown")
                val label = resolveLabel(app, front)
                val (spec, updatedTs) = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProgressiveFrictionEngine.evaluateAppAttempt(
                    pkg = front,
                    appLabel = label,
                    recentAttemptTimestamps = attemptMap[front].orEmpty(),
                    nowMs = nowWall,
                    baseTapCount = YumaoPrefs.frictionBaseTapCount(app),
                    isBlacklist = frontInBlacklist,
                )
                val nextMap = attemptMap.toMutableMap()
                nextMap[front] = updatedTs
                YumaoPrefs.saveFrictionAttemptHistoryMap(app, nextMap)
                runOnMain {
                    if (spec.escalateToSanctuary && sanctuaryMode != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF) {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchPortalPullback(
                            context = app,
                            blockedPkg = front,
                            reason = spec.headline,
                        )
                    } else {
                        WindowOverlayGuard.showProgressiveFrictionOverlay(
                            context = app,
                            targetPkg = front,
                            appLabel = label,
                            spec = spec,
                            isUtility = isUtilityNow,
                        )
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.HOPPING_SANCTUARY_RESET -> {
                hoppingDetector.reset()
                TelemetryBlackbox.recordEvent(app, "policy_hopping_reset")
                if (nowWall - lastGateLaunchWallMs >= 1_600L) {
                    lastGateLaunchWallMs = nowWall
                    runOnMain {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                            context = app,
                            cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.LOW_RESISTANCE_RESET.code,
                            reason = unified.reason,
                        )
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.EXIT_CATCHBACK_RING -> {
                if (nowWall - lastGateLaunchWallMs >= 1_600L && !LiveEnforcerGateActivity.isShowing) {
                    lastGateLaunchWallMs = nowWall
                    runOnMain {
                        LiveEnforcerGateActivity.launchLiveRequired(
                            context = app,
                            reason = liveGateDec.reason,
                            offlineSec = liveGateDec.offlineSec,
                            strikesIn10m = liveGateDec.strikesIn10m,
                            cooldownSec = liveGateDec.cooldownRemainingSec,
                        )
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.SANCTUARY_NIGHT_CURFEW -> {
                if (nowWall - lastGateLaunchWallMs >= 1_500L && !io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing) {
                    lastGateLaunchWallMs = nowWall
                    TelemetryBlackbox.recordEvent(app, "policy_night_curfew")
                    runOnMain {
                        WindowOverlayGuard.dismissGuardLockOverlays()
                        if (unified.shouldKickHomeFirst) runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                            context = app,
                            cardCode = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.BEDTIME_CURFEW.code,
                            reason = unified.reason,
                        )
                    }
                }
                return
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.HARD_BLOCK_OVERLAY,
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.ALLOW_SAFE -> {
                if (unified.action == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedPolicyAction.ALLOW_SAFE) {
                    val hasAnyLegalPassNow = activePassValidNow || restDayActive ||
                        (YumaoPrefs.activeBreakPkg(app) == "*" && nowWall < YumaoPrefs.tempUnfreezeUntilWallMs(app))
                    val tunnelDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionAppTunnelEngine.evaluateTunnel(
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionTunnelInput(
                            frontPackage = front,
                            ownPackage = app.packageName,
                            channelCode = YumaoPrefs.activeMissionChannelCode(app),
                            customAllowedPackages = YumaoPrefs.activeMissionCustomPkgs(app),
                            activeUntilWallMs = YumaoPrefs.activeMissionUntilWallMs(app),
                            nowMs = nowWall,
                            focusSliceRunning = focusRunning,
                            hasActiveBreakPass = hasAnyLegalPassNow,
                            isImePackage = isDynamicImePackage(front),
                            isSystemEssential = isSystemCoreOrPhone,
                            isSystemOrgan = front in detectedOrganPackages,
                            systemToolsAlwaysExempt = YumaoPrefs.systemToolsAlwaysExempt(app),
                            isGeminiOrHelper = isGeminiOrHelperNow,
                            isHomeLauncher = isHomeLauncherNow,
                        ),
                    )
                    if (tunnelDec.shouldRedirect) {
                        TelemetryBlackbox.recordEvent(app, "mission_tunnel_redirect_${tunnelDec.channelCode}")
                        TelemetryBlackbox.recordTrace(app, "policy", "tunnel_redirect_${tunnelDec.channelCode}", front)
                        runOnMain { WindowOverlayGuard.showMissionTunnelRedirectOverlay(app, tunnelDec) }
                        return
                    }
                    val wavePkg = YumaoPrefs.pendingMidSessionCheckPkg(app)
                    val waveDue = YumaoPrefs.pendingMidSessionCheckWallMs(app)
                    if (wavePkg == front && waveDue > 0L && nowWall >= waveDue) {
                        YumaoPrefs.clearPendingMidSessionCheck(app)
                        TelemetryBlackbox.recordEvent(app, "policy_wave2_shown")
                        runOnMain { WindowOverlayGuard.showMidSessionWaveCheckOverlay(app, front, resolveLabel(app, front)) }
                        return
                    }
                }
                // V26.12.0 SINGLE-ARBITER RULE: never fall through into legacy FocusArbiterEngine after UnifiedPopupPolicyEngine decides!
                return
            }
        }

        // Legacy fallback path when Sanctuary is OFF or supplemental Live media tracking continues
        val persistedFlipUntil = YumaoPrefs.silentFlipUntilWallMs(app)
        if (persistedFlipUntil > 0L && nowWall >= persistedFlipUntil) {
            YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
            YumaoPrefs.resetConsecutiveLockHits(app)
        }

        if (rawLiveOn || front in ProtectedAppPolicy.GEMINI_PACKAGES) {
            firstOfflineWallMs = 0L
        } else if (firstOfflineWallMs == 0L) {
            firstOfflineWallMs = nowWall
        }

        val effectiveLastSeenMs = YumaoPrefs.lastCompanionSeenWallMs(app).let { if (it > 0L) it else firstOfflineWallMs }
        val ctx = ArbiterContext(
            frontPackage = front,
            ownPackage = app.packageName,
            ownUiResumed = ownUiResumed,
            detectedHomePackages = detectedHomes,
            studyWorkPackages = YumaoPrefs.studyToolPackages(app),
            lifeUtilityPackages = YumaoPrefs.lifeUtilityPackages(app),
            entertainmentPackages = YumaoPrefs.blacklistPackages(app),
            extraSafePackages = YumaoPrefs.extraSafePackages(app),
            dynamicImePackages = detectedImePackages,
            dynamicOrganPackages = detectedOrganPackages,
            companionMode = YumaoPrefs.companionMode(app),
            companionEnforced = YumaoPrefs.companionEnforced(app),
            catchBack8sEnabled = YumaoPrefs.catchBack8sEnabled(app),
            silentFlip3mEnabled = YumaoPrefs.silentFlip3mEnabled(app),
            defensiveLockActive = lockDec.shouldKeepLocked,
            activeFocusSliceRunning = focusRunning,
            activeWorkProfile = YumaoPrefs.activeWorkProfile(app),
            micOrVoiceLiveActive = hw.effectiveMicOrVoice,
            screenShareActive = hw.effectiveScreenShare,
            cameraLiveActive = hw.effectiveCamera,
            connectingProtectUntilMs = YumaoPrefs.connectingProtectUntilWallMs(app),
            lastCompanionSeenMs = effectiveLastSeenMs,
            activePassPkg = YumaoPrefs.activeBreakPkg(app),
            activePassUntilMs = YumaoPrefs.tempUnfreezeUntilWallMs(app),
            circuitBreakerPaused = circuitBreaker.isPaused(nowWall),
            hoppingDriftDetected = hopped,
            recentHopCount = hopCount,
            consecutiveLockHits = YumaoPrefs.consecutiveLockHits(app),
            silentFlipUntilMs = YumaoPrefs.silentFlipUntilWallMs(app),
            guidedVisionOverlayActive = latestGuidedVisionOverlay,
            mediaMutualYieldActive = liveEval.state == LiveFrameworkState.MEDIA_MUTUAL_YIELD ||
                liveEval.state == LiveFrameworkState.YIELD_COOLDOWN ||
                liveEval.state == LiveFrameworkState.NIGHT_OR_BUFFER_STANDBY,
            mediaYieldReason = liveEval.yieldReason,
            dayPhase = dayPhase,
            emergencyReceiptPending = YumaoPrefs.emergencyPendingReceiptLabel(app).isNotBlank(),
            nowMs = nowWall,
        )

        val decision = FocusArbiterEngine.arbitrate(ctx)
        if (decision.companionSatisfied) {
            YumaoPrefs.setLastCompanionSeenWallMs(app, nowWall)
        }

        when (decision.kind) {
            ArbiterDecisionKind.ALLOW -> {
                val tunnelDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionAppTunnelEngine.evaluateTunnel(
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionTunnelInput(
                        frontPackage = front,
                        ownPackage = app.packageName,
                        channelCode = YumaoPrefs.activeMissionChannelCode(app),
                        customAllowedPackages = YumaoPrefs.activeMissionCustomPkgs(app),
                        activeUntilWallMs = YumaoPrefs.activeMissionUntilWallMs(app),
                        nowMs = nowWall,
                        focusSliceRunning = focusRunning,
                        hasActiveBreakPass = activePassValidNow || restDayActive,
                        isImePackage = isDynamicImePackage(front),
                        isSystemEssential = isSystemCoreOrPhone,
                        isSystemOrgan = front in detectedOrganPackages,
                        systemToolsAlwaysExempt = YumaoPrefs.systemToolsAlwaysExempt(app),
                        isGeminiOrHelper = isGeminiOrHelperNow,
                        isHomeLauncher = isHomeLauncherNow,
                    ),
                )
                if (tunnelDec.shouldRedirect) {
                    TelemetryBlackbox.recordEvent(app, "mission_tunnel_redirect_${tunnelDec.channelCode}")
                    runOnMain { WindowOverlayGuard.showMissionTunnelRedirectOverlay(app, tunnelDec) }
                    return
                }
                if (ownUiResumed || (!WindowOverlayGuard.isGuardLockSticky() && front !in detectedHomes)) {
                    runOnMain { WindowOverlayGuard.dismissGuardLockOverlays() }
                }
            }
            ArbiterDecisionKind.SHOW_UTILITY_TIMED_PASS -> {
                val label = resolveLabel(app, front)
                runOnMain { WindowOverlayGuard.showUtilityTimedPassOverlay(app, front, label) }
            }
            ArbiterDecisionKind.SHOW_UNCLASSIFIED_TRIAGE -> {
                val label = resolveLabel(app, front)
                runOnMain { WindowOverlayGuard.showUnclassifiedTriageOverlay(app, front, label) }
            }
            ArbiterDecisionKind.SHOW_EXIT_CATCH_BACK -> {
                if (!WindowOverlayGuard.isGuardLockShowing() && decision.triggerCircuitBreakerCheck && circuitBreaker.recordInterceptHit(front, nowWall)) {
                    runOnMain { WindowOverlayGuard.dismissGuardLockOverlays() }
                    return
                }
                runOnMain {
                    WindowOverlayGuard.showExitCatchBackOverlay(
                        app,
                        awaySec = decision.awayFromCompanionSec,
                        mode = ctx.companionMode,
                        reason = decision.reason,
                    )
                }
            }
            ArbiterDecisionKind.SHOW_APP_HOPPING_SNIPER -> {
                hoppingDetector.reset()
                runOnMain { WindowOverlayGuard.showHoppingSniperOverlay(app, hopCount, decision.reason) }
            }
            ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK -> {
                val isKnownEntertainment = decision.tier == AppTier.ENTERTAINMENT_STRICT
                if (!isKnownEntertainment && decision.triggerCircuitBreakerCheck && circuitBreaker.recordInterceptHit(front, nowWall)) {
                    YumaoDb.get(app).saveMemory(
                        kind = "system_audit",
                        title = "防误锁熔断已触发（暂停 60s）",
                        content = "3 秒内连续触发 5 次系统循环拦截（包名：$front），已自动退避 60 秒。",
                    )
                    runOnMain { WindowOverlayGuard.dismissGuardLockOverlays() }
                    return
                }
                if (!fromWatchdog && (lastBlockedPkg != front || (nowWall - lastBlockedAtMs) > 6_000L)) {
                    lastBlockedPkg = front
                    lastBlockedAtMs = nowWall
                    YumaoPrefs.incrementConsecutiveLockHits(app)
                }
                if (decision.forceSilentFlipSec > 0 && YumaoPrefs.silentFlipUntilWallMs(app) <= nowWall) {
                    YumaoPrefs.setSilentFlipUntilWallMs(app, nowWall + decision.forceSilentFlipSec * 1000L)
                }
                val label = resolveLabel(app, front)
                runOnMain {
                    runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                    WindowOverlayGuard.showHardInterceptOverlay(
                        app,
                        blockedPkg = front,
                        appLabel = label,
                        reason = decision.reason,
                        forceSilentFlipSec = decision.forceSilentFlipSec,
                    )
                }
            }
        }
    }

    override fun onInterrupt() = trailLiveSwitch.cancel()

    override fun onDestroy() {
        trailLiveSwitch.cancel()
        watchdogAlive = false
        workerHandler?.removeCallbacks(arbiterWatchdog)
        main.removeCallbacks(arbiterWatchdog)
        runCatching { workerThread?.quitSafely() }
        workerThread = null
        workerHandler = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun resolveTrueForegroundPackage(app: Context): String? {
        val wins = runCatching { windows }.getOrNull().orEmpty()
        var bestPkg: String? = null
        var bestLayer = -1
        try {
            for (w in wins) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = runCatching { w.root }.getOrNull() ?: continue
                try {
                    val p = root.packageName?.toString()?.trim().orEmpty()
                    if (p.isNotEmpty() && p != app.packageName && p != "com.android.systemui" && !isDynamicImePackage(p)) {
                        if (w.isFocused || w.isActive || w.layer >= bestLayer) {
                            bestLayer = w.layer
                            bestPkg = p
                            if (w.isFocused) break
                        }
                    }
                } finally {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) wins.forEach { runCatching { it.recycle() } }
        }
        val bestLooksLikeHome = bestPkg.isNullOrEmpty() ||
            bestPkg in detectedHomes ||
            bestPkg.lowercase().contains("launcher")
        if (bestLooksLikeHome) {
            val usagePkgFast = UsageStatsCollector.queryLatestResumedPackageSync(app, 6_000L)
            if (!usagePkgFast.isNullOrEmpty() && ProtectedAppPolicy.isCameraQrOrPermissionPackage(usagePkgFast)) {
                return usagePkgFast
            }
        }
        if (!bestPkg.isNullOrEmpty()) return bestPkg

        // Cross-check with UsageEvents ACTIVITY_RESUMED (excluding IMEs & SystemUI)
        val usagePkg = UsageStatsCollector.queryLatestResumedPackageSync(app, 5_000L)
        if (!usagePkg.isNullOrEmpty() && usagePkg != app.packageName && usagePkg != "com.android.systemui" && !isDynamicImePackage(usagePkg)) {
            return usagePkg
        }
        return runCatching { rootInActiveWindow?.packageName?.toString()?.trim() }.getOrNull()
            ?.takeIf { it.isNotEmpty() && it != app.packageName && it != "com.android.systemui" && !isDynamicImePackage(it) }
    }

    private fun refreshDynamicImesIfNeeded(app: Context, force: Boolean) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && nowElapsed - lastImeRefreshElapsedMs < 60_000L && detectedImePackages.isNotEmpty()) return
        lastImeRefreshElapsedMs = nowElapsed

        val pkgs = LinkedHashSet<String>()
        val labeled = ArrayList<Pair<String, String>>()
        val seen = HashSet<String>()
        val pm = app.packageManager

        fun addIme(pkg: String?, labelHint: String = "") {
            val clean = pkg?.trim().orEmpty()
            if (clean.isEmpty() || clean == app.packageName) return
            pkgs.add(clean)
            if (seen.add(clean)) {
                val lbl = labelHint.ifBlank { resolveLabel(app, clean) }
                labeled.add(clean to lbl)
            }
        }

        runCatching {
            val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { imi ->
                addIme(imi.packageName, imi.loadLabel(pm)?.toString().orEmpty())
            }
            imm?.inputMethodList?.forEach { imi ->
                addIme(imi.packageName, imi.loadLabel(pm)?.toString().orEmpty())
            }
        }
        runCatching {
            val defIme = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
            if (defIme.contains('/')) {
                addIme(defIme.substringBefore('/'))
            }
        }
        runCatching {
            val intent = Intent("android.view.InputMethod")
            val services = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(intent, 0)
            }
            services.forEach { ri ->
                addIme(ri.serviceInfo?.packageName, ri.loadLabel(pm)?.toString().orEmpty())
            }
        }
        detectedImePackages = pkgs
        detectedImeDetails = labeled
    }

    private fun refreshDynamicOrgansIfNeeded(app: Context, force: Boolean) {
        if (!force && detectedOrganPackages.isNotEmpty()) return
        val pm = app.packageManager
        val found = LinkedHashSet<String>()
        val details = ArrayList<Pair<String, String>>()
        val probes = listOf(
            Intent(Intent.ACTION_PICK).apply { type = "image/*" },
            Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) },
            Intent("android.media.action.IMAGE_CAPTURE"),
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (probe in probes) {
            runCatching {
                val infos = if (Build.VERSION.SDK_INT >= 33) {
                    pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(probe, 0)
                }
                for (ri in infos) {
                    val ai = ri.activityInfo?.applicationInfo
                    val p = ri.activityInfo?.packageName?.trim().orEmpty()
                    val isSystemComponent = ai != null &&
                        ((ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0)
                    val isKnownMediaVerify = p in ProtectedAppPolicy.MEDIA_AND_VERIFY_PACKAGES
                    if (p.isNotEmpty() && p != app.packageName && (isSystemComponent || isKnownMediaVerify) && found.add(p)) {
                        details.add(p to resolveLabel(app, p))
                    }
                }
            }
        }
        val oemGameExclude = setOf("com.vivo.game", "com.bbk.game", "com.xiaomi.gamecenter", "com.heytap.market")
        val browsersAndBlacklist = (ProtectedAppPolicy.BROWSER_PACKAGES - ProtectedAppPolicy.SYSTEM_BROWSER_PACKAGES) +
            YumaoPrefs.blacklistPackages(app) +
            oemGameExclude
        runCatching {
            val allApps = if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
            for (ai in allApps) {
                val p = ai.packageName?.trim().orEmpty()
                if (p.isEmpty() || p == app.packageName || p in browsersAndBlacklist) continue
                val isSys = (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                if (isSys && found.add(p)) {
                    details.add(p to resolveLabel(app, p))
                }
            }
        }
        detectedOrganPackages = found + detectedGeminiHelperPackages
        detectedOrganDetails = details
    }

    private fun refreshDynamicGeminiHelpersIfNeeded(app: Context, force: Boolean) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && nowElapsed - lastHelperRefreshElapsedMs < 60_000L && detectedGeminiHelperPackages.isNotEmpty()) return
        lastHelperRefreshElapsedMs = nowElapsed

        val helpers = LinkedHashSet<String>()
        val pm = app.packageManager
        val thirdPartyBrowsers = ProtectedAppPolicy.BROWSER_PACKAGES - ProtectedAppPolicy.SYSTEM_BROWSER_PACKAGES
        val excluded = thirdPartyBrowsers + YumaoPrefs.blacklistPackages(app) + app.packageName

        fun addPkg(raw: String?) {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || clean in excluded) return
            helpers.add(clean)
        }

        val secureKeys = listOf(
            "assistant",
            "voice_interaction_service",
            "voice_recognition_service",
            "accessibility_button_targets",
            "accessibility_shortcut_target_service",
        )
        for (key in secureKeys) {
            runCatching {
                val raw = Settings.Secure.getString(app.contentResolver, key).orEmpty()
                raw.split(':').forEach { entry ->
                    val candidate = entry.trim().substringBefore('/')
                    if (candidate.contains('.')) addPkg(candidate)
                }
            }
        }

        val actProbes = listOf(
            Intent(Intent.ACTION_VOICE_COMMAND),
            Intent(Intent.ACTION_ASSIST),
            Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.ACCESSIBILITY_SHORTCUT_TARGET"),
            Intent("android.speech.action.WEB_SEARCH"),
        )
        for (probe in actProbes) {
            runCatching {
                val infos = if (Build.VERSION.SDK_INT >= 33) {
                    pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(probe, 0)
                }
                infos.forEach { addPkg(it.activityInfo?.packageName) }
            }
        }

        val svcProbes = listOf(
            Intent("android.service.voice.VoiceInteractionService"),
            Intent("android.speech.RecognitionService"),
        )
        for (probe in svcProbes) {
            runCatching {
                val infos = if (Build.VERSION.SDK_INT >= 33) {
                    pm.queryIntentServices(probe, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentServices(probe, 0)
                }
                infos.forEach { addPkg(it.serviceInfo?.packageName) }
            }
        }

        detectedGeminiHelperPackages = helpers
        if (helpers.isNotEmpty()) {
            detectedOrganPackages = detectedOrganPackages + helpers
        }
    }

    private fun tickV13TaintChatAndEscalation(app: Context, nowWall: Long) {
        val front = latestFrontPackage.orEmpty()
        val focusRunning = YumaoPrefs.microBlockEndWallMs(app) > nowWall

        // 1. Challenge Code Taint accumulation
        val chState = YumaoPrefs.activeChallengeState(app)
        if (chState != null && focusRunning && front.isNotEmpty() && !ownUiResumed) {
            val tier = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine.classifyPackage(
                pkg = front,
                ownPackage = app.packageName,
                detectedHomePackages = detectedHomes,
                studyWorkPackages = YumaoPrefs.studyToolPackages(app),
                lifeUtilityPackages = YumaoPrefs.lifeUtilityPackages(app),
                entertainmentPackages = YumaoPrefs.blacklistPackages(app),
                extraSafePackages = YumaoPrefs.extraSafePackages(app),
                dynamicImePackages = detectedImePackages,
                dynamicOrganPackages = detectedOrganPackages,
            )
            val activeProf = YumaoPrefs.activeWorkProfile(app)
            val baseAllowed = tier == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier.CONSTITUTIONAL_NEVER_BLOCK ||
                tier == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier.STUDY_WORK_WHITELIST
            val authorized = if (tier == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier.STUDY_WORK_WHITELIST &&
                activeProf != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile.GENERAL_STUDY
            ) {
                FocusArbiterEngine.isPermittedUnderProfile(front, activeProf, YumaoPrefs.studyToolPackages(app))
            } else baseAllowed
            val next = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine.accumulateUnauthorizedUsage(
                state = chState,
                pkg = front,
                deltaSec = 2,
                isAuthorizedForSlice = authorized,
            )
            if (next != chState) {
                YumaoPrefs.setActiveChallengeState(app, next)
                if (next.status == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus.TAINTED && lastTaintWarnedCode != next.code) {
                    lastTaintWarnedCode = next.code
                    main.post {
                        android.widget.Toast.makeText(
                            app,
                            "⚠️ 挑战码 ${next.code} 已被「${resolveLabel(app, front)}」污染作废！",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }

        // 2. Continuous empty Gemini chat tracker + Active Push-Back when idling >=15m inside Gemini with 0 output
        if (front in ProtectedAppPolicy.GEMINI_PACKAGES && !focusRunning) {
            if (YumaoPrefs.continuousGeminiChatStartWallMs(app) <= 0L) {
                YumaoPrefs.setContinuousGeminiChatStartWallMs(app, nowWall)
            }
            val startWall = YumaoPrefs.continuousGeminiChatStartWallMs(app)
            val contMin = if (startWall > 0L && nowWall > startWall) ((nowWall - startWall) / 60_000L).toInt() else 0
            val (studyMinCached, aiMinCached) = ArbiterRuntimeCache.getTodayStudyAndAiMin(app)
            val verifiedUnitsCached = ArbiterRuntimeCache.getTodayVerificationTriple(app).first
            val workMin = studyMinCached + (verifiedUnitsCached * 10)
            val aiAudit = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine.auditEmptyAiChat(
                aiChatMin = aiMinCached,
                completedWorkMin = workMin,
                continuousGeminiChatMin = contMin,
            )
            if (aiAudit.redLight && contMin >= 15 && !ownUiResumed && (nowWall - lastEmptyChatNudgeWallMs) >= 15 * 60_000L) {
                lastEmptyChatNudgeWallMs = nowWall
                WindowOverlayGuard.showNextStepRelayOverlay(
                    app,
                    completedLabel = "Gemini 连续空聊已 ${contMin}m · 切回 15m 实干",
                    rewardMin = 0,
                )
            }
        } else if (focusRunning) {
            YumaoPrefs.setContinuousGeminiChatStartWallMs(app, 0L)
        }

        // 3. 3-Stage Proactive Escalator & Idle Anchor (with Wartime Study Override & Screen-Off setAlarmClock)
        val wartime = YumaoPrefs.isForceStudyOverrideActive(app, nowWall)
        val fastTest = YumaoPrefs.fastTestEscalationEnabled(app)
        val idleThresh = if (fastTest) 1 else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.IDLE_TRIGGER_MIN
        val s2Delay = if (fastTest) 1 else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.STAGE_2_DELAY_MIN
        val s3Delay = if (fastTest) 2 else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.STAGE_3_DELAY_MIN
        val phase = GeminiLiveProbe.resolveCurrentDayPhase(app, nowWall)
        val isStudyWin = wartime || (
            phase != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.BEDTIME_SHIELD &&
                phase != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.MIDDAY_BUFFER
            )
        val legalYield = YumaoPrefs.manualYieldUntilWallMs(app) > nowWall ||
            YumaoPrefs.tempUnfreezeUntilWallMs(app) > nowWall ||
            latestLiveFrameworkState == LiveFrameworkState.MEDIA_MUTUAL_YIELD ||
            latestLiveFrameworkState == LiveFrameworkState.YIELD_COOLDOWN

        if (focusRunning || legalYield || !isStudyWin) {
            YumaoPrefs.clearEscalationState(app, nowWall)
            if (scheduledEscalationForAnchorMs != 0L) {
                scheduledEscalationForAnchorMs = 0L
                RefreezeAlarmReceiver.cancelEscalationTick(app)
            }
            return
        }
        var idleSince = YumaoPrefs.idleAnchorWallMs(app)
        if (idleSince <= 0L) {
            idleSince = nowWall
            YumaoPrefs.setIdleAnchorWallMs(app, idleSince)
        }
        if (YumaoPrefs.escalationStage1WallMs(app) <= 0L && scheduledEscalationForAnchorMs != idleSince) {
            scheduledEscalationForAnchorMs = idleSince
            RefreezeAlarmReceiver.scheduleNextEscalationTick(app, idleSince + idleThresh * 60_000L)
        }
        val escDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.evaluateEscalation(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationContext(
                isStudyWindow = isStudyWin,
                hasActiveFocusSlice = focusRunning,
                hasLegalYield = legalYield,
                idleSinceWallMs = idleSince,
                stage1FiredWallMs = YumaoPrefs.escalationStage1WallMs(app),
                ignoredOrScreenOff = false,
                nowWallMs = nowWall,
                idleThresholdMin = idleThresh,
                stage2DelayMin = s2Delay,
                stage3DelayMin = s3Delay,
            ),
        )
        if (escDec.shouldLaunchTakeover && escDec.stage.level > YumaoPrefs.escalationStage(app)) {
            val s1Ms = YumaoPrefs.escalationStage1WallMs(app).let { if (it > 0L) it else nowWall }
            YumaoPrefs.setEscalationState(app, escDec.stage.level, s1Ms)
            RefreezeAlarmReceiver.triggerEscalationTakeover(app, escDec.stage.level, escDec.reason)
            RefreezeAlarmReceiver.scheduleNextEscalationTick(app, nowWall + (if (fastTest) 1L else 3L) * 60_000L)
        }
    }

    private fun isDynamicImePackage(pkg: String): Boolean {
        if (pkg in detectedImePackages) return true
        val low = pkg.lowercase()
        return low.contains("inputmethod") ||
            low.contains("keyboard") ||
            low.contains("gboard") ||
            low.contains("sogou") ||
            low.contains("baidu.input") ||
            low.contains("iflytek") ||
            low.contains("secime") ||
            low.contains("wetype") ||
            low.contains("doubao") ||
            (low.contains("bytedance") && (low.contains("ime") || low.contains("input"))) ||
            (low.contains("larus") && (low.contains("ime") || low.contains("nova"))) ||
            low.endsWith(".ime")
    }

    fun performTap(xRatio: Float, yRatio: Float, onResult: ((Boolean) -> Unit)? = null): Boolean {
        val dm = resources.displayMetrics
        val px = (xRatio * dm.widthPixels).coerceIn(1f, (dm.widthPixels - 1).coerceAtLeast(1).toFloat())
        val py = (yRatio * dm.heightPixels).coerceIn(1f, (dm.heightPixels - 1).coerceAtLeast(1).toFloat())
        return dispatchTapPoint(px, py, onResult)
    }

    private fun dispatchTapPoint(px: Float, py: Float, onResult: ((Boolean) -> Unit)? = null): Boolean {
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onResult?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onResult?.invoke(false)
                }
            },
            null,
        )
    }

    private fun scanLiveSignals(force: Boolean) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && nowElapsed - lastWindowScanElapsedMs < 1_400L) return
        lastWindowScanElapsedMs = nowElapsed
        val wins = runCatching { windows }.getOrNull().orEmpty()
        var shareFound = false
        var floatingGemini = false
        var guidedVisionOn = false
        var fullscreenLiveUi = false
        var gvState = GuidedVisionButtonState.ABSENT
        var gvBounds: Rect? = null
        try {
            for (w in wins) {
                val root = runCatching { w.root }.getOrNull() ?: continue
                try {
                    val pkg = root.packageName?.toString()?.trim().orEmpty()
                    val isGemini = pkg == ProtectedAppPolicy.GEMINI_PACKAGE || pkg == ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE
                    if (isGemini && (w.type == AccessibilityWindowInfo.TYPE_SYSTEM || w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY || pkg != latestFrontPackage)) {
                        val txt = collectCompactText(root)
                        val classified = GeminiBridgeParser.classifyGuidedVisionNodeText(txt)
                        if (classified == GuidedVisionButtonState.ACTIVE_ON) {
                            guidedVisionOn = true
                            floatingGemini = true
                            gvState = GuidedVisionButtonState.ACTIVE_ON
                        } else if (classified == GuidedVisionButtonState.READY_OFF) {
                            gvState = GuidedVisionButtonState.READY_OFF
                        } else if (txt.contains("live", ignoreCase = true) || txt.contains("静音") || txt.contains("结束")) {
                            floatingGemini = true
                        }
                    } else if (isGemini && pkg == latestFrontPackage) {
                        val txt = collectCompactText(root)
                        val hasComposer = hasAnyEditableComposer(root)
                        val hasLiveHud = txt.contains("结束 Live", ignoreCase = true) ||
                            txt.contains("End Live", ignoreCase = true) ||
                            ((txt.contains("静音") || txt.contains("Mute", ignoreCase = true)) &&
                                (txt.contains("共享屏幕") || txt.contains("打开摄像头") || txt.contains("暂停") || txt.contains("Live", ignoreCase = true)))
                        if (hasLiveHud && !hasComposer) {
                            fullscreenLiveUi = true
                        }
                    } else if (pkg == "com.android.systemui" || pkg == "android" || w.type != AccessibilityWindowInfo.TYPE_APPLICATION) {
                        val txt = collectCompactText(root)
                        if (txt.contains("屏幕共享") || txt.contains("正在投屏") || txt.contains("sharing screen", ignoreCase = true)) {
                            shareFound = true
                        }
                        val foundGv = findGuidedVisionButtonNode(root)
                        if (foundGv != null) {
                            val combinedSt = GeminiBridgeParser.classifyGuidedVisionNodeText(txt)
                            gvState = if (combinedSt == GuidedVisionButtonState.READY_OFF) {
                                GuidedVisionButtonState.READY_OFF
                            } else {
                                foundGv.first
                            }
                            gvBounds = foundGv.second
                        }
                    }
                } finally {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) wins.forEach { runCatching { it.recycle() } }
        }
        latestShareChipActive = shareFound
        latestGeminiFloatingLive = floatingGemini
        latestGuidedVisionOverlay = guidedVisionOn
        latestGeminiFullscreenLiveUi = fullscreenLiveUi
        guidedVisionButtonState = gvState
        guidedVisionButtonBounds = gvBounds
    }

    private fun hasAnyEditableComposer(node: AccessibilityNodeInfo?, depth: Int = 0): Boolean {
        if (node == null || depth > 5) return false
        if (node.isEditable) return true
        val count = node.childCount.coerceAtMost(10)
        for (i in 0 until count) {
            val ch = node.getChild(i) ?: continue
            val hit = hasAnyEditableComposer(ch, depth + 1)
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() }
            if (hit) return true
        }
        return false
    }

    private fun findGuidedVisionButtonNode(node: AccessibilityNodeInfo?, depth: Int = 0): Pair<GuidedVisionButtonState, Rect>? {
        if (node == null || depth > 5) return null
        val t = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()} ${node.viewIdResourceName.orEmpty()}".trim()
        val st = GeminiBridgeParser.classifyGuidedVisionNodeText(t)
        if (st != GuidedVisionButtonState.ABSENT) {
            val r = Rect()
            node.getBoundsInScreen(r)
            if (!r.isEmpty) return st to r
        }
        val count = node.childCount.coerceAtMost(14)
        for (i in 0 until count) {
            val ch = node.getChild(i) ?: continue
            val res = findGuidedVisionButtonNode(ch, depth + 1)
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() }
            if (res != null) return res
        }
        return null
    }

    private fun scanGeminiOutputForDispatchOrder(app: Context, force: Boolean): GeminiDispatchOrder? {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && nowElapsed - lastHarvestScanElapsedMs < 1_400L) return pendingHarvestedOrder
        lastHarvestScanElapsedMs = nowElapsed
        val wins = runCatching { windows }.getOrNull().orEmpty()
        var harvested: GeminiDispatchOrder? = null
        var bestFullText = ""
        try {
            for (w in wins) {
                val root = runCatching { w.root }.getOrNull() ?: continue
                try {
                    val pkg = root.packageName?.toString()?.trim().orEmpty()
                    if (pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) continue
                    val fullText = collectScreenTextForHarvest(root)
                    if (fullText.length > bestFullText.length) {
                        bestFullText = fullText
                    }
                    val order = GeminiBridgeParser.parseDispatchOrder(fullText, System.currentTimeMillis())
                    if (order != null) {
                        harvested = order
                        break
                    }
                    // Also fallback to 【语锚指令】 if no full 【语锚调度】 present
                    val dir = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol.parseYumaoDirective(fullText)
                    if (dir != null) {
                        harvested = GeminiDispatchOrder(
                            mode = if (dir.actionType == "unfreeze") "放风" else "专注",
                            allowAppQuery = "",
                            allowMinutes = dir.minutes.coerceIn(0, 45),
                            focusAnchor12 = (dir.tomorrowFirstStep.ifBlank { dir.mistakeTip }).take(12),
                            pullbackAfterMin = dir.minutes.coerceIn(0, 180),
                            verifyQuestion = dir.mistakeTip,
                            tomorrowFirstStep = dir.tomorrowFirstStep,
                            rawLine = dir.rawMatched,
                            harvestedAtMs = System.currentTimeMillis(),
                        )
                        break
                    }
                } finally {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) wins.forEach { runCatching { it.recycle() } }
        }
        if (bestFullText.isNotBlank()) {
            val natural = GeminiBridgeParser.extractLatestGeminiNaturalReply(bestFullText)
            val orderJson = if (harvested != null) GeminiBridgeParser.encodeDispatchOrder(harvested) else ""
            if (natural.isNotBlank() || orderJson.isNotBlank()) {
                YumaoPrefs.setLastHarvestedSnapshot(
                    context = app,
                    rawText = natural,
                    charCount = bestFullText.length,
                    orderJson = orderJson,
                    nowMs = System.currentTimeMillis(),
                )
            }
        }
        if (harvested != null && harvested.hashSignature() != YumaoPrefs.lastHarvestedOrderHash(app)) {
            pendingHarvestedOrder = harvested
        }
        return harvested
    }

    private fun tryAutoFillPendingGeminiBrief(app: Context) {
        if (trailLiveSwitch.armed) return
        val brief = YumaoPrefs.lastPendingGeminiBrief(app).trim()
        if (brief.isEmpty()) return
        val hash = brief.hashCode().toString()
        if (hash == lastAutoInjectBriefHash) return
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        try {
            val pkg = root.packageName?.toString()?.trim().orEmpty()
            if (pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) return
            val edit = findEmptyEditableNode(root) ?: return
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, brief)
            }
            if (edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                lastAutoInjectBriefHash = hash
                YumaoPrefs.setLastPendingGeminiBrief(app, "")
            }
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { edit.recycle() }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
        }
    }

    private fun findEmptyEditableNode(node: AccessibilityNodeInfo?, depth: Int = 0): AccessibilityNodeInfo? {
        if (node == null || depth > 10) return null
        if (node.isEditable && node.text.isNullOrBlank()) {
            return node
        }
        for (i in 0 until node.childCount.coerceAtMost(14)) {
            val ch = node.getChild(i) ?: continue
            val hit = findEmptyEditableNode(ch, depth + 1)
            if (hit != null) {
                if (hit !== ch) {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() }
                }
                return hit
            }
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() }
        }
        return null
    }

    private fun collectCompactText(node: AccessibilityNodeInfo?, depth: Int = 0): String {
        if (node == null || depth > 5) return ""
        val sb = StringBuilder()
        node.text?.let { sb.append(it).append(' ') }
        node.contentDescription?.let { sb.append(it).append(' ') }
        val count = node.childCount.coerceAtMost(12)
        for (i in 0 until count) {
            val ch = node.getChild(i) ?: continue
            sb.append(collectCompactText(ch, depth + 1))
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() }
        }
        return sb.toString()
    }

    private fun collectScreenTextForHarvest(node: AccessibilityNodeInfo?, depth: Int = 0): String {
        val lines = ArrayList<String>()
        val charBudget = intArrayOf(28_000)
        val nodeBudget = intArrayOf(420)
        collectBottomUpLines(node, depth, lines, charBudget, nodeBudget)
        return lines.asReversed().joinToString("\n")
    }

    private fun collectBottomUpLines(
        node: AccessibilityNodeInfo?,
        depth: Int,
        outReverse: ArrayList<String>,
        remainingChars: IntArray,
        remainingNodes: IntArray,
    ) {
        if (node == null || depth > 32 || remainingChars[0] <= 0 || remainingNodes[0] <= 0) return
        remainingNodes[0] -= 1
        if (node.isEditable) return
        val t = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val combined = when {
            t.isNotBlank() -> t
            desc.isNotBlank() && desc.length >= 4 -> desc
            else -> ""
        }
        val count = node.childCount.coerceAtMost(80)
        // Visit bottom-most children first (so newest reply fits inside charBudget); reversed at root for chronological reading order.
        for (i in (count - 1) downTo 0) {
            val ch = node.getChild(i) ?: continue
            collectBottomUpLines(ch, depth + 1, outReverse, remainingChars, remainingNodes)
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() }
            if (remainingChars[0] <= 0 || remainingNodes[0] <= 0) break
        }
        if (combined.isNotBlank() && remainingChars[0] > 0) {
            outReverse.add(combined)
            remainingChars[0] -= combined.length + 1
        }
    }

    private fun resolveInstalledHomePackages(context: Context): Set<String> = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val pm = context.packageManager
        val list = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        list.mapNotNull { it.activityInfo?.packageName }.toSet()
    }.getOrDefault(emptySet())

    private fun resolveLabel(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        val ai = if (Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(ai).toString()
    }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }

    companion object {
        @Volatile var instance: AnchorA11yService? = null
        @Volatile var lastPassiveGeminiConnectArmMs: Long = 0L
            private set
        @Volatile var ownUiResumed: Boolean = false
        @Volatile var sanctuaryResumed: Boolean = false
        @Volatile var verificationOrQuizShowing: Boolean = false
        @Volatile var ownAppTransitionGraceUntilMs: Long = 0L

        fun armOwnTransitionGrace(durationMs: Long = 1_800L) {
            ownAppTransitionGraceUntilMs = System.currentTimeMillis() + durationMs.coerceIn(500L, 4_000L)
        }
        @Volatile var latestFrontPackage: String? = null
        @Volatile var latestShareChipActive: Boolean = false
        @Volatile var latestGeminiFloatingLive: Boolean = false
        @Volatile var latestGuidedVisionOverlay: Boolean = false
        @Volatile var latestGeminiFullscreenLiveUi: Boolean = false
        @Volatile var latestGeminiInTextOnlyMode: Boolean = false
        @Volatile var latestLiveOnline: Boolean = false
        @Volatile var latestCameraOrScreenActive: Boolean = false
        @Volatile var strictVisionCameraOfflineSec: Int = 0
        @Volatile var latestLiveFrameworkState: LiveFrameworkState = LiveFrameworkState.LIVE_PULLBACK_REQUIRED
        @Volatile var latestLiveYieldReason: String = ""
        @Volatile var guidedVisionButtonState: GuidedVisionButtonState = GuidedVisionButtonState.ABSENT
        @Volatile var guidedVisionButtonBounds: Rect? = null
        @Volatile var detectedImePackages: Set<String> = emptySet()
        @Volatile var detectedImeDetails: List<Pair<String, String>> = emptyList()
        @Volatile var detectedOrganPackages: Set<String> = emptySet()
        @Volatile var detectedOrganDetails: List<Pair<String, String>> = emptyList()
        @Volatile var detectedGeminiHelperPackages: Set<String> = emptySet()
        @Volatile var pendingHarvestedOrder: GeminiDispatchOrder? = null
        @Volatile var watchdogAlive: Boolean = false
        @Volatile var lastWatchdogTickMs: Long = 0L
        @Volatile var latestOfflineSinceWallMs: Long = 0L

        val GUIDED_VISION_COMPONENT = ComponentName(
            "com.google.android.apps.bard",
            "com.google.android.apps.bard.shellapp.VisualInterpreterShortcutActivity",
        )

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return enabled.contains(AnchorA11yService::class.java.name)
        }

        fun onInstantLiveDrop(context: Context) {
            val svc = instance ?: return
            val app = context.applicationContext ?: context
            svc.main.post {
                if (YumaoPrefs.a11yGuardEnabled(app)) {
                    svc.scanLiveSignals(force = true)
                    svc.evaluateAndEnforce(app, System.currentTimeMillis(), fromWatchdog = false)
                }
            }
        }

        fun harvestNow(context: Context): GeminiDispatchOrder? {
            val svc = instance ?: return pendingHarvestedOrder
            return svc.scanGeminiOutputForDispatchOrder(context.applicationContext ?: context, force = true)
        }

        fun resolveAccessibilityButtonTargets(context: Context): List<String> = runCatching {
            Settings.Secure.getString(context.contentResolver, "accessibility_button_targets")
                .orEmpty()
                .split(':')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())

        /**
         * Screenless 1-Tap Guided Vision ("随行视界") / Gemini Live Launcher:
         * 1) If already in SCREEN_SHARE mode with voice Live online (without share yet), fire notification "屏幕" PendingIntent.
         * 2) If Live is already active, jump losslessly via notification contentIntent.
         * 3) Launch `VisualInterpreterShortcutActivity` directly (system accessibility shortcut target) without needing on-screen button!
         * 4) Fallback to tapping the SystemUI Accessibility Button bounds if visible, then VOICE_COMMAND / Gemini App.
         */
        fun triggerGuidedVisionShortcut(context: Context): Pair<Boolean, String> {
            val app = context.applicationContext ?: context
            YumaoPrefs.armConnectingProtectWindow(app, 25)

            if (YumaoPrefs.companionMode(app) == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode.SCREEN_SHARE &&
                AnchorLiveNotifListener.liveNotificationActive &&
                !AnchorLiveNotifListener.notifScreenShareActive &&
                AnchorLiveNotifListener.triggerNotificationScreenShare()
            ) {
                return true to "Live 已在线 · 已直触发通知栏「共享屏幕」"
            }

            if (AnchorLiveNotifListener.liveNotificationActive && latestLiveOnline && AnchorLiveNotifListener.triggerReturnToActiveLive()) {
                return true to "已无损切回进行中的 Gemini Live"
            }

            if (!latestLiveOnline &&
                AnchorLiveNotifListener.pausedResumeAvailable &&
                AnchorLiveNotifListener.triggerPausedResume()
            ) {
                TelemetryBlackbox.recordTrace(app, "live", "live_notif_resume")
                return true to "已一键无损续连暂停中的 Gemini Live"
            }

            // Screenless direct Intent launch using real Android 16 accessibility shortcut component
            val targets = resolveAccessibilityButtonTargets(app)
            val geminiTarget = targets.firstOrNull {
                it.contains("bard", true) || it.contains("googlequicksearchbox", true) || it.contains("随行")
            }
            val cn = geminiTarget?.takeIf { it.contains('/') }?.let { ComponentName.unflattenFromString(it) }
                ?: GUIDED_VISION_COMPONENT

            val launchedWithCategory = runCatching {
                app.startActivity(
                    Intent(Intent.ACTION_MAIN).apply {
                        addCategory("android.intent.category.ACCESSIBILITY_SHORTCUT_TARGET")
                        component = cn
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
                true
            }.getOrDefault(false)
            if (launchedWithCategory) {
                return true to "已请求打开随行入口，请确认 Live 是否接通"
            }

            val launchedDirect = runCatching {
                app.startActivity(
                    Intent().apply {
                        component = cn
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
                true
            }.getOrDefault(false)
            if (launchedDirect) {
                return true to "已请求打开随行入口，请确认 Live 是否接通"
            }

            // Fallback: tap on-screen SystemUI Accessibility Button if visible
            val svc = instance
            val bounds = guidedVisionButtonBounds
            if (svc != null && bounds != null && !bounds.isEmpty && guidedVisionButtonState != GuidedVisionButtonState.ACTIVE_ON) {
                val tapped = svc.dispatchTapPoint(bounds.exactCenterX(), bounds.exactCenterY())
                if (tapped) {
                    return true to "已触发左侧「随行视界」无障碍悬浮按钮"
                }
            }

            // Voice command intent fallback
            val voiceLaunched = runCatching {
                app.startActivity(
                    Intent(Intent.ACTION_VOICE_COMMAND).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
                true
            }.getOrDefault(false)
            if (voiceLaunched) return true to "已唤起系统语音 / Gemini Live 入口"

            return GeminiLiveProbe.copyContextAndLaunchGemini(app, extraScenario = "请求开启 Gemini Live / 随行视界")
        }

        fun triggerScreenShareNow(context: Context): Pair<Boolean, String> {
            val app = context.applicationContext ?: context
            YumaoPrefs.armConnectingProtectWindow(app, 25)
            if (AnchorLiveNotifListener.triggerNotificationScreenShare()) {
                return true to "已通过通知底层一键触发「共享屏幕」"
            }
            return triggerGuidedVisionShortcut(app)
        }
    }
}
