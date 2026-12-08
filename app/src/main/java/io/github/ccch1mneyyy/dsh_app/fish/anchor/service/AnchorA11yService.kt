package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ForegroundGuardContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InterceptAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InterceptCircuitBreaker
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard

/**
 * Dual-layer foreground Accessibility guard & Live screen-share signal sensor:
 * - Dynamically resolves installed HOME launchers into Tier 0 constitutional protection.
 * - Immediately catches overdue timed passes on every window change.
 * - Routes foreground transitions via `AppTierGuardEngine`:
 *   Tier 0 (never lock) | Tier 1 (study whitelist) | Tier 2 (utility 3m/5m overlay) | Tier 3+ (hard intercept).
 * - Runs a 3s/5-hit self-locking circuit breaker so launchers/permissions can never be bricked.
 */
class AnchorA11yService : AccessibilityService() {
    private val circuitBreaker = InterceptCircuitBreaker()
    @Volatile private var detectedHomes: Set<String> = emptySet()
    @Volatile private var lastWindowScanElapsedMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val app = applicationContext ?: this
        detectedHomes = resolveInstalledHomePackages(app)
        AnchorGuardianService.startIfEnabled(app)
        WindowOverlayGuard.showOrUpdateCapsule(app)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val app = applicationContext ?: this
        val nowWall = System.currentTimeMillis()
        EntertainmentFreezeController.checkAndEnforceOverdueRefreeze(app)

        val pkg = event?.packageName?.toString()?.trim()
        val evtType = event?.eventType ?: 0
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
        val front = latestFrontPackage ?: return

        val liveSnap = runCatching { GeminiLiveProbe.collectSnapshotSync(app) }.getOrNull()
        val liveOn = LiveCompanionEngine.isLiveReallyOnline(
            audioInComm = liveSnap?.audioInComm == true,
            hasLiveNotification = AnchorLiveNotifListener.liveNotificationActive,
            hasFloatingLiveOrShareChip = latestShareChipActive || latestGeminiFloatingLive,
        )
        latestLiveOnline = liveOn

        val textQuota = LiveCompanionEngine.computeTextQuota(
            todayLiveSec = YumaoPrefs.todayLiveOnlineSec(app),
            todayGeminiTextUsedSec = YumaoPrefs.todayGeminiTextUsedSec(app),
        )
        val lockDecision = EntertainmentFreezeController.evaluateCurrentDefensiveLock(app)

        val decision = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(
                frontPackage = front,
                ownPackage = app.packageName,
                ownUiResumed = ownUiResumed,
                detectedHomePackages = detectedHomes,
                studyWorkPackages = YumaoPrefs.studyToolPackages(app),
                lifeUtilityPackages = YumaoPrefs.lifeUtilityPackages(app),
                entertainmentPackages = YumaoPrefs.blacklistPackages(app),
                extraSafePackages = YumaoPrefs.extraSafePackages(app),
                defensiveLockActive = lockDecision.shouldKeepLocked,
                activePassPkg = YumaoPrefs.activeBreakPkg(app),
                activePassUntilMs = YumaoPrefs.tempUnfreezeUntilWallMs(app),
                nowMs = nowWall,
                circuitBreakerPaused = circuitBreaker.isPaused(nowWall),
                liveOnline = liveOn,
                liveTextQuotaBlocked = textQuota.blocked,
            ),
        )

        when (decision.action) {
            InterceptAction.ALLOW -> {
                WindowOverlayGuard.dismissInterceptOverlays()
            }
            InterceptAction.PROMPT_UTILITY_TIMED_PASS -> {
                val label = resolveLabel(app, front)
                WindowOverlayGuard.showUtilityTimedPassOverlay(app, front, label)
            }
            InterceptAction.BLOCK_ENTERTAINMENT_OR_LOCKED -> {
                if (decision.triggerCircuitBreakerCheck && circuitBreaker.recordInterceptHit(front, nowWall)) {
                    YumaoDb.get(app).saveMemory(
                        kind = "fragment",
                        title = "🛡️ 触发防误锁熔断保护（暂停 60s）",
                        content = "3 秒内连续触发 5 次拦截（包名：$front），已自动退避 60 秒防止死锁。",
                    )
                    WindowOverlayGuard.dismissInterceptOverlays()
                    return
                }
                val label = resolveLabel(app, front)
                WindowOverlayGuard.showHardInterceptOverlay(app, front, label, decision.reason)
            }
            InterceptAction.PROMPT_LIVE_TEXT_QUOTA -> {
                WindowOverlayGuard.showProactivePromptOverlay(
                    app,
                    title = "Gemini 文字配额需靠 Live 供能",
                    body = decision.reason,
                    actionLabel = "连 Gemini Live",
                )
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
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
        try {
            for (w in wins) {
                val root = runCatching { w.root }.getOrNull() ?: continue
                try {
                    val pkg = root.packageName?.toString()?.trim().orEmpty()
                    val isGemini = pkg == ProtectedAppPolicy.GEMINI_PACKAGE || pkg == ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE
                    if (isGemini && (w.type == AccessibilityWindowInfo.TYPE_SYSTEM || pkg != latestFrontPackage)) {
                        val txt = collectCompactText(root)
                        if (txt.contains("live", ignoreCase = true) || txt.contains("静音") || txt.contains("结束")) {
                            floatingGemini = true
                        }
                    } else if (pkg == "com.android.systemui" || pkg == "android") {
                        val txt = collectCompactText(root)
                        if (txt.contains("屏幕共享") || txt.contains("正在投屏") || txt.contains("sharing screen", ignoreCase = true)) {
                            shareFound = true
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
        @Volatile var latestLiveOnline: Boolean = false

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return enabled.contains(AnchorA11yService::class.java.name)
        }
    }
}
