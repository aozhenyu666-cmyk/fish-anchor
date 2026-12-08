package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppHoppingDetector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbiterDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InterceptCircuitBreaker
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard

/**
 * V10 Single Active Arbiter Foreground Accessibility Guard:
 * - Fixes overlay self-dismiss flicker by ignoring ownPackage overlay window events unless ownUiResumed is true.
 * - Routes foreground events through FocusArbiterEngine + AppHoppingDetector + HardwareLiveSignals.
 * - Supports Gemini Text Homepage, Screen Share, and Guided Vision ("随行视界") companion tracking.
 */
class AnchorA11yService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val circuitBreaker = InterceptCircuitBreaker()
    private val hoppingDetector = AppHoppingDetector()
    @Volatile private var detectedHomes: Set<String> = emptySet()
    @Volatile private var lastWindowScanElapsedMs: Long = 0L
    @Volatile private var lastArbiterEvalMs: Long = 0L
    @Volatile private var lastBlockedPkg: String = ""
    @Volatile private var lastBlockedAtMs: Long = 0L

    private val arbiterWatchdog = object : Runnable {
        override fun run() {
            val app = applicationContext ?: this@AnchorA11yService
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val interactive = pm?.isInteractive ?: true
            lastWatchdogTickMs = System.currentTimeMillis()
            if (!interactive) {
                main.postDelayed(this, 5_000L)
                return
            }
            val now = lastWatchdogTickMs
            EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)
            val flipUntil = YumaoPrefs.silentFlipUntilWallMs(app)
            if (flipUntil > 0L && now >= flipUntil) {
                YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
                YumaoPrefs.resetConsecutiveLockHits(app)
            }
            val needsWatch = !ownUiResumed && YumaoPrefs.a11yGuardEnabled(app) && (
                YumaoPrefs.companionEnforced(app) ||
                    YumaoPrefs.tempUnfreezeUntilWallMs(app) > now ||
                    YumaoPrefs.microBlockEndWallMs(app) > now ||
                    YumaoPrefs.silentFlipUntilWallMs(app) > now
                )
            if (needsWatch) {
                val activePkg = runCatching { rootInActiveWindow?.packageName?.toString()?.trim() }.getOrNull()
                if (!activePkg.isNullOrEmpty() && activePkg != app.packageName && !isInputMethodPackage(activePkg)) {
                    latestFrontPackage = activePkg
                }
                scanLiveSignals(force = false)
                evaluateAndEnforce(app, now, fromWatchdog = true)
            }
            main.postDelayed(this, 2_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        watchdogAlive = true
        val app = applicationContext ?: this
        detectedHomes = resolveInstalledHomePackages(app)
        AnchorLiveSignalSensor.ensureWatchers(app)
        AnchorGuardianService.startIfEnabled(app)
        WindowOverlayGuard.showOrUpdateCapsule(app)
        main.removeCallbacks(arbiterWatchdog)
        main.postDelayed(arbiterWatchdog, 2_000L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val app = applicationContext ?: this
        val nowWall = System.currentTimeMillis()
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)

        val pkg = event?.packageName?.toString()?.trim()
        val evtType = event?.eventType ?: 0

        // Critical flicker fix: NEVER let our own WindowManager overlay overwrite latestFrontPackage
        if (pkg == app.packageName && !ownUiResumed) {
            return
        }

        if (!pkg.isNullOrEmpty() && !isInputMethodPackage(pkg)) {
            val isSwitch = evtType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                evtType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
            val isSysTransient = pkg == "com.android.systemui" && evtType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            if (!isSysTransient && (isSwitch || latestFrontPackage.isNullOrBlank())) {
                latestFrontPackage = pkg
            }
        }

        scanLiveSignals(force = false)
        if (YumaoPrefs.floatingCapsuleEnabled(app)) {
            WindowOverlayGuard.showOrUpdateCapsule(app)
        }

        if (!YumaoPrefs.a11yGuardEnabled(app)) return
        evaluateAndEnforce(app, nowWall, fromWatchdog = false)
    }

    private fun evaluateAndEnforce(app: Context, nowWall: Long, fromWatchdog: Boolean) {
        val front = latestFrontPackage ?: return

        // Debounce same-window spam (<220ms) while keeping watchdog responsive every 2s
        if (!ownUiResumed && !fromWatchdog && (nowWall - lastArbiterEvalMs) < 220L && WindowOverlayGuard.isInterceptShowing()) {
            return
        }
        lastArbiterEvalMs = nowWall

        val hw = AnchorLiveSignalSensor.collectSync(app)
        latestLiveOnline = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera || latestGuidedVisionOverlay

        val ignoredForHop = detectedHomes + ProtectedAppPolicy.GEMINI_PACKAGES + setOf(app.packageName, "com.android.systemui")
        val (hopped, hopCount) = if (fromWatchdog) {
            false to 0
        } else {
            hoppingDetector.recordForeground(front, ignoredForHop, nowWall)
        }

        val microEnd = YumaoPrefs.microBlockEndWallMs(app)
        val focusRunning = microEnd > nowWall
        val lockDec = EntertainmentFreezeController.evaluateCurrentDefensiveLock(app)
        val persistedFlipUntil = YumaoPrefs.silentFlipUntilWallMs(app)
        if (persistedFlipUntil > 0L && nowWall >= persistedFlipUntil) {
            YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
            YumaoPrefs.resetConsecutiveLockHits(app)
        }

        val ctx = ArbiterContext(
            frontPackage = front,
            ownPackage = app.packageName,
            ownUiResumed = ownUiResumed,
            detectedHomePackages = detectedHomes,
            studyWorkPackages = YumaoPrefs.studyToolPackages(app),
            lifeUtilityPackages = YumaoPrefs.lifeUtilityPackages(app),
            entertainmentPackages = YumaoPrefs.blacklistPackages(app),
            extraSafePackages = YumaoPrefs.extraSafePackages(app),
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
            lastCompanionSeenMs = YumaoPrefs.lastCompanionSeenWallMs(app),
            activePassPkg = YumaoPrefs.activeBreakPkg(app),
            activePassUntilMs = YumaoPrefs.tempUnfreezeUntilWallMs(app),
            circuitBreakerPaused = circuitBreaker.isPaused(nowWall),
            hoppingDriftDetected = hopped,
            recentHopCount = hopCount,
            consecutiveLockHits = YumaoPrefs.consecutiveLockHits(app),
            silentFlipUntilMs = YumaoPrefs.silentFlipUntilWallMs(app),
            guidedVisionOverlayActive = latestGuidedVisionOverlay,
            nowMs = nowWall,
        )

        val decision = FocusArbiterEngine.arbitrate(ctx)
        if (decision.companionSatisfied) {
            YumaoPrefs.setLastCompanionSeenWallMs(app, nowWall)
        }

        when (decision.kind) {
            ArbiterDecisionKind.ALLOW -> {
                if (ownUiResumed || !WindowOverlayGuard.isNonAutoDismissOverlay() || front !in detectedHomes) {
                    WindowOverlayGuard.dismissInterceptOverlays()
                }
            }
            ArbiterDecisionKind.SHOW_UTILITY_TIMED_PASS -> {
                val label = resolveLabel(app, front)
                WindowOverlayGuard.showUtilityTimedPassOverlay(app, front, label)
            }
            ArbiterDecisionKind.SHOW_EXIT_CATCH_BACK -> {
                if (decision.triggerCircuitBreakerCheck && circuitBreaker.recordInterceptHit(front, nowWall)) {
                    WindowOverlayGuard.dismissInterceptOverlays()
                    return
                }
                WindowOverlayGuard.showExitCatchBackOverlay(
                    app,
                    awaySec = decision.awayFromCompanionSec,
                    mode = ctx.companionMode,
                    reason = decision.reason,
                )
            }
            ArbiterDecisionKind.SHOW_APP_HOPPING_SNIPER -> {
                hoppingDetector.reset()
                WindowOverlayGuard.showHoppingSniperOverlay(app, hopCount, decision.reason)
            }
            ArbiterDecisionKind.SHOW_HARD_BRICK_BLOCK -> {
                if (decision.triggerCircuitBreakerCheck && circuitBreaker.recordInterceptHit(front, nowWall)) {
                    YumaoDb.get(app).saveMemory(
                        kind = "fragment",
                        title = "防误锁熔断已触发（暂停 60s）",
                        content = "3 秒内连续触发 5 次拦截（包名：$front），已自动退避 60 秒。",
                    )
                    WindowOverlayGuard.dismissInterceptOverlays()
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

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        watchdogAlive = false
        main.removeCallbacks(arbiterWatchdog)
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun performTap(xRatio: Float, yRatio: Float, onResult: ((Boolean) -> Unit)? = null): Boolean {
        val dm = resources.displayMetrics
        val px = (xRatio * dm.widthPixels).coerceIn(1f, (dm.widthPixels - 1).coerceAtLeast(1).toFloat())
        val py = (yRatio * dm.heightPixels).coerceIn(1f, (dm.heightPixels - 1).coerceAtLeast(1).toFloat())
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
        if (!force && nowElapsed - lastWindowScanElapsedMs < 1_500L) return
        lastWindowScanElapsedMs = nowElapsed
        val wins = runCatching { windows }.getOrNull().orEmpty()
        var shareFound = false
        var floatingGemini = false
        var guidedVisionFound = false
        try {
            for (w in wins) {
                val root = runCatching { w.root }.getOrNull() ?: continue
                try {
                    val pkg = root.packageName?.toString()?.trim().orEmpty()
                    val isGemini = pkg == ProtectedAppPolicy.GEMINI_PACKAGE || pkg == ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE
                    if (isGemini && (w.type == AccessibilityWindowInfo.TYPE_SYSTEM || pkg != latestFrontPackage)) {
                        val txt = collectCompactText(root)
                        if (txt.contains("随行视界") || txt.contains("引导视界")) {
                            guidedVisionFound = true
                            floatingGemini = true
                        } else if (txt.contains("live", ignoreCase = true) || txt.contains("静音") || txt.contains("结束")) {
                            floatingGemini = true
                        }
                    } else if (pkg == "com.android.systemui" || pkg == "android") {
                        val txt = collectCompactText(root)
                        if (txt.contains("屏幕共享") || txt.contains("正在投屏") || txt.contains("sharing screen", ignoreCase = true)) {
                            shareFound = true
                        }
                        if (txt.contains("随行视界")) {
                            guidedVisionFound = true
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
        latestGuidedVisionOverlay = guidedVisionFound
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

    private fun isInputMethodPackage(pkg: String): Boolean {
        val low = pkg.lowercase()
        return low.contains("inputmethod") || low.contains("keyboard") || low.contains("gboard") || low.contains("sogou") || low.contains("wetype")
    }

    companion object {
        @Volatile var instance: AnchorA11yService? = null
        @Volatile var ownUiResumed: Boolean = false
        @Volatile var latestFrontPackage: String? = null
        @Volatile var latestShareChipActive: Boolean = false
        @Volatile var latestGeminiFloatingLive: Boolean = false
        @Volatile var latestGuidedVisionOverlay: Boolean = false
        @Volatile var latestLiveOnline: Boolean = false
        @Volatile var watchdogAlive: Boolean = false
        @Volatile var lastWatchdogTickMs: Long = 0L

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return enabled.contains(AnchorA11yService::class.java.name)
        }
    }
}
