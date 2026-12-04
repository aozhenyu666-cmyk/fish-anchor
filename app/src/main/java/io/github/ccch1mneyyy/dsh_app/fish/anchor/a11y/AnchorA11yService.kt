package io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNodeMatcher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SafeForegroundPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SystemWindowSignalMatcher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LiveSignalEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.AnchorLockActivity

/**
 * Multi-window AccessibilityService:
 * - Scans ALL visible TYPE_APPLICATION windows (catches split-screen & floating entertainment windows).
 * - Tracks `lastGeminiForegroundWallMs` for clipboard anti-cheat origin verification.
 * - Immediately pulls back `AnchorLockActivity` if user escapes `SILENCE_3M` / `FLIP_CHOICE` / `FALLBACK_TASK` / `DEFAULT_LOCK`.
 */
class AnchorA11yService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val app = applicationContext ?: this
        AnchorStore.init(app)
        if (AnchorStore.config(app).lockEnabled) {
            AnchorKeeperService.ensureRunning(app)
            KeepAliveWatchdog.schedule(app)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val evtType = event?.eventType ?: 0
        val pkg = event?.packageName?.toString()?.trim()
        if (!pkg.isNullOrEmpty() && !SafeForegroundPolicy.isInputMethodPackage(pkg)) {
            val isWindowSwitch = evtType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            val isWindowsChanged = evtType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
            val isTransientSys = pkg == "com.android.systemui" && !isWindowSwitch
            if (!isTransientSys && (isWindowSwitch || isWindowsChanged || latestFrontPackage.isNullOrBlank())) {
                updateFrontPackageIfChanged(pkg)
            }
        }
        if (GeminiNodeMatcher.isGeminiPackage(latestFrontPackage) || GeminiNodeMatcher.isGeminiPackage(pkg)) {
            lastGeminiSeenElapsedMs = SystemClock.elapsedRealtime()
            AnchorStore.lastGeminiForegroundWallMs = System.currentTimeMillis()
        }

        refreshWindowSignals(force = evtType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || evtType == AccessibilityEvent.TYPE_WINDOWS_CHANGED)
        enforceImmediateZeroEscapeIfNeeded()

        val nowWall = System.currentTimeMillis()
        if (!AnchorKeeperService.isRunning && nowWall - lastKeeperReviveWallMs >= 60_000L) {
            lastKeeperReviveWallMs = nowWall
            val app = applicationContext ?: this
            AnchorStore.init(app)
            if (AnchorStore.config(app).lockEnabled) {
                AnchorKeeperService.ensureRunning(app)
                KeepAliveWatchdog.schedule(app)
            }
        }

        val frontPkg = latestFrontPackage
        if (GeminiNodeMatcher.isGeminiPackage(frontPkg) ||
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTamperPolicy.isSettingsPackage(frontPkg)
        ) {
            val root = runCatching { rootInActiveWindow }.getOrNull()
            if (root != null) {
                try {
                    val sb = StringBuilder()
                    collectText(root, sb, 0, 120)
                    val txt = sb.toString().trim()
                    if (GeminiNodeMatcher.isGeminiPackage(frontPkg)) {
                        latestGeminiScreenText = txt.ifEmpty { null }
                    } else {
                        latestGeminiScreenText = null
                        if (txt.isNotEmpty()) {
                            LiveTamperGuard.onWindowEvaluated(this, frontPkg, txt)
                        }
                    }
                } finally {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
                }
            }
        } else {
            latestGeminiScreenText = null
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun launchIntent(intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        true
    }.getOrDefault(false)

    fun performTap(xRatio: Float, yRatio: Float, onResult: ((Boolean) -> Unit)? = null): Boolean {
        val dm = resources.displayMetrics
        val maxW = (dm.widthPixels - 1).coerceAtLeast(1).toFloat()
        val maxH = (dm.heightPixels - 1).coerceAtLeast(1).toFloat()
        val px = (xRatio * dm.widthPixels).coerceIn(1f, maxW)
        val py = (yRatio * dm.heightPixels).coerceIn(1f, maxH)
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

    private fun enforceImmediateZeroEscapeIfNeeded() {
        val app = applicationContext ?: this
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        if (!cfg.lockEnabled) return
        val rt = AnchorStore.runtime
        // Only hard-pull instantaneously during SILENCE_3M / FOCUS_BLOCK / FALLBACK_TASK.
        // Gemini windows rely on AnchorStateMachine's 1500ms transition debounce so Bard<->GSA<->Camera never false-lock.
        val strictImmediate = rt.state == AnchorState.SILENCE_3M ||
            rt.state == AnchorState.FOCUS_BLOCK ||
            rt.state == AnchorState.FALLBACK_TASK
        if (!strictImmediate) return

        val visible = visibleAppPackages.ifEmpty {
            listOfNotNull(latestFrontPackage?.takeIf { it.isNotBlank() })
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        val eval = SafeForegroundPolicy.evaluateVisiblePackages(
            visibleAppPackages = visible,
            state = rt.state,
            config = cfg,
            ownPackage = packageName,
            ownUiResumed = AnchorStore.ownUiResumed,
            calibratorShowing = io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.CoordinateCalibratorOverlay.isShowing(),
            activePermitPkg = AnchorStateMachine.effectiveActivePermitPkg(rt, nowElapsed),
        )
        if (!eval.allowed) {
            if (nowElapsed - lastPullBackElapsedMs >= 450L) {
                lastPullBackElapsedMs = nowElapsed
                AnchorStore.lastBlockedPackage = eval.blockedPackage.orEmpty()
                val i = Intent(app, AnchorLockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("blockedPackage", eval.blockedPackage.orEmpty())
                    putExtra("reason", eval.reason)
                }
                launchIntent(i)
            }
        }
    }

    private fun updateFrontPackageIfChanged(pkg: String) {
        val prev = latestFrontPackage
        latestFrontPackage = pkg
        if (GeminiNodeMatcher.isGeminiPackage(pkg)) {
            val nowElapsed = SystemClock.elapsedRealtime()
            lastGeminiAppWindowElapsedMs = nowElapsed
            lastGeminiSeenElapsedMs = nowElapsed
            AnchorStore.lastGeminiForegroundWallMs = System.currentTimeMillis()
        }
        if (prev != pkg) {
            if (!GeminiNodeMatcher.isGeminiPackage(pkg)) {
                latestGeminiScreenText = null
            }
            LiveSignalEngine.notifySignalChanged(applicationContext)
        }
    }

    fun refreshWindowSignals(force: Boolean = false) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && nowElapsed - lastWindowScanElapsedMs < 800L) return
        lastWindowScanElapsedMs = nowElapsed

        val wins = runCatching { windows }.getOrNull().orEmpty()
        var shareChipFound = false
        var camChipFound = false
        var geminiOverlayFound = false
        var activeAppPkg: String? = null
        val visibleApps = LinkedHashSet<String>(6)
        val summaryList = ArrayList<String>(6)
        val sysUiSampleTokens = ArrayList<String>(12)
        val rect = Rect()

        try {
            for (w in wins.sortedByDescending { it.layer }) {
                w.getBoundsInScreen(rect)
                if (rect.isEmpty) continue
                val root = runCatching { w.root }.getOrNull() ?: continue
                try {
                    val rootPkg = root.packageName?.toString()?.trim().orEmpty()
                    val type = w.type
                    if (type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                        rootPkg.isNotEmpty() &&
                        !SafeForegroundPolicy.isInputMethodPackage(rootPkg) &&
                        rootPkg != "com.android.systemui"
                    ) {
                        visibleApps.add(rootPkg)
                        if (activeAppPkg == null && (w.isActive || w.isFocused)) {
                            activeAppPkg = rootPkg
                        } else if (activeAppPkg == null) {
                            activeAppPkg = rootPkg
                        }
                    }

                    val isOverlayOrSys = type == AccessibilityWindowInfo.TYPE_SYSTEM ||
                        type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
                    val isGeminiWin = GeminiNodeMatcher.isGeminiPackage(rootPkg)
                    val isSysOrOemWin = rootPkg == "com.android.systemui" ||
                        rootPkg == "android" ||
                        rootPkg.startsWith("com.vivo.") ||
                        rootPkg.startsWith("com.iqoo.")

                    if (isGeminiWin) {
                        lastGeminiSeenElapsedMs = nowElapsed
                        AnchorStore.lastGeminiForegroundWallMs = System.currentTimeMillis()
                    }

                    if (!isOverlayOrSys && !isGeminiWin && !isSysOrOemWin) continue
                    if (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTamperPolicy.isSettingsPackage(rootPkg)) continue

                    val texts = ArrayList<String>(24)
                    val viewIds = ArrayList<String>(24)
                    collectWindowSignals(root, texts, viewIds, depth = 0, maxNodes = 80)

                    var matchedTag = ""
                    if (!isGeminiWin) {
                        if (SystemWindowSignalMatcher.hasSystemScreenShareIndicator(texts, viewIds)) {
                            shareChipFound = true
                            matchedTag = "SHARE"
                        }
                        if ((rootPkg == "com.android.systemui" || rootPkg == "android") &&
                            SystemWindowSignalMatcher.hasSystemCameraIndicator(texts, viewIds)
                        ) {
                            camChipFound = true
                            matchedTag = if (matchedTag.isEmpty()) "CAM" else "$matchedTag+CAM"
                        }
                    } else if (isOverlayOrSys || (!w.isActive && !w.isFocused)) {
                        if (SystemWindowSignalMatcher.hasGeminiFloatingLiveIndicator(texts, viewIds, isOverlayOrSys)) {
                            geminiOverlayFound = true
                            matchedTag = "GEMINI_LIVE"
                        }
                    }

                    if (rootPkg == "com.android.systemui" && sysUiSampleTokens.size < 12) {
                        for (t in texts) {
                            val clean = t.trim().take(24)
                            if (clean.isNotEmpty() && sysUiSampleTokens.size < 12) sysUiSampleTokens.add(clean)
                        }
                        for (v in viewIds) {
                            val clean = v.substringAfterLast('/').trim().take(24)
                            if (clean.isNotEmpty() && sysUiSampleTokens.size < 12) sysUiSampleTokens.add("#$clean")
                        }
                    }

                    if (summaryList.size < 6 && (isGeminiWin || matchedTag.isNotEmpty() || isOverlayOrSys)) {
                        summaryList.add("${rootPkg.ifBlank { "?" }}(t=$type,m=$matchedTag)")
                    }
                } finally {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) {
                wins.forEach { runCatching { it.recycle() } }
            }
        }

        visibleAppPackages = visibleApps.toSet()
        if (!activeAppPkg.isNullOrEmpty()) {
            latestFrontPackage = activeAppPkg
            if (GeminiNodeMatcher.isGeminiPackage(activeAppPkg)) {
                lastGeminiAppWindowElapsedMs = nowElapsed
                lastGeminiSeenElapsedMs = nowElapsed
                AnchorStore.lastGeminiForegroundWallMs = System.currentTimeMillis()
            }
        }
        latestSystemShareChipActive = shareChipFound
        latestSystemCameraChipActive = camChipFound
        latestGeminiOverlayActive = geminiOverlayFound
        latestWindowDebugSummary = summaryList.joinToString(", ")
        latestSystemUiSample = sysUiSampleTokens.joinToString(" | ")
    }

    private fun collectText(node: AccessibilityNodeInfo, out: StringBuilder, depth: Int, maxChars: Int) {
        if (depth > 16 || out.length >= maxChars) return
        val t = node.text?.toString()?.trim()
        val d = node.contentDescription?.toString()?.trim()
        if (!t.isNullOrEmpty()) out.append(t).append('\n')
        if (!d.isNullOrEmpty() && d != t) out.append(d).append('\n')
        for (i in 0 until node.childCount) {
            if (out.length >= maxChars) break
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            try {
                collectText(child, out, depth + 1, maxChars)
            } finally {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < 33) runCatching { child.recycle() }
            }
        }
    }

    private fun collectWindowSignals(
        node: AccessibilityNodeInfo,
        texts: MutableList<String>,
        viewIds: MutableList<String>,
        depth: Int,
        maxNodes: Int,
    ) {
        if (depth > 12 || texts.size + viewIds.size >= maxNodes) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { texts.add(it.take(80)) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { texts.add(it.take(80)) }
        node.viewIdResourceName?.trim()?.takeIf { it.isNotEmpty() }?.let { viewIds.add(it.take(80)) }
        for (i in 0 until node.childCount) {
            if (texts.size + viewIds.size >= maxNodes) break
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            try {
                collectWindowSignals(child, texts, viewIds, depth + 1, maxNodes)
            } finally {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < 33) runCatching { child.recycle() }
            }
        }
    }

    companion object {
        @Volatile var instance: AnchorA11yService? = null
            private set
        @Volatile var latestFrontPackage: String? = null
            private set
        @Volatile var visibleAppPackages: Set<String> = emptySet()
            private set
        @Volatile var latestGeminiScreenText: String? = null
            private set
        @Volatile var lastWindowScanElapsedMs: Long = 0L
            private set
        @Volatile var lastGeminiSeenElapsedMs: Long = 0L
            private set
        @Volatile var lastGeminiAppWindowElapsedMs: Long = 0L
            private set
        @Volatile var latestSystemShareChipActive: Boolean = false
            private set
        @Volatile var latestSystemCameraChipActive: Boolean = false
            private set
        @Volatile var latestGeminiOverlayActive: Boolean = false
            private set
        @Volatile var latestWindowDebugSummary: String = ""
            private set
        @Volatile var latestSystemUiSample: String = ""
            private set
        @Volatile private var lastKeeperReviveWallMs: Long = 0L
        @Volatile private var lastPullBackElapsedMs: Long = 0L

        fun isBound(): Boolean = instance != null

        fun isConnected(context: Context): Boolean {
            if (instance != null) return true
            val cn = ComponentName(context.packageName, AnchorA11yService::class.java.name)
            val enabled = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            }.getOrNull().orEmpty()
            return enabled.contains(cn.flattenToString()) || enabled.contains(cn.flattenToShortString())
        }

        fun resolveCurrentFrontPackage(): String? {
            val cached = latestFrontPackage?.trim().orEmpty()
            if (cached.isNotEmpty()) return cached
            val active = runCatching {
                val root = instance?.rootInActiveWindow ?: return@runCatching null
                try {
                    root.packageName?.toString()?.trim()
                } finally {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
                }
            }.getOrNull()
            if (!active.isNullOrEmpty() && !SafeForegroundPolicy.isInputMethodPackage(active)) {
                latestFrontPackage = active
                return active
            }
            return null
        }
    }
}
