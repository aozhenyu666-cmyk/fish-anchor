package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierDecisionKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThreeTierLockInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.BlockGateActivity

/**
 * Companion Next distilled Accessibility service (replaces legacy 2,146-line AnchorA11yService):
 * - Preserves constitutional IME / camera / QR / system permission immunity.
 * - Preserves real-time foreground stopwatch ticks + ThreeTierLockEngine gating.
 * - Preserves screenless Gemini Live launch (`VisualInterpreterShortcutActivity`),
 *   auto `ACTION_SET_TEXT` brief injection, and bottom-up reply harvesting.
 * - Removes legacy 5s Live drop penalty & multi-arbiter FocusArbiterEngine chaos.
 */
class AnchorA11yService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var lastAutoInjectBriefHash: String = ""
    private var lastKickMs: Long = 0L
    private var lastTickMs: Long = 0L
    private var homePackages: Set<String> = emptySet()

    private val stopwatchTicker = object : Runnable {
        override fun run() {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive == false) {
                A11yUsageStopwatch.resetGapOnScreenOff()
            } else {
                val pkg = latestFrontPackage.orEmpty()
                if (pkg.isNotEmpty() && pkg != packageName) {
                    A11yUsageStopwatch.recordForegroundTick(applicationContext, pkg)
                }
            }
            main.postDelayed(this, 2_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        homePackages = resolveInstalledHomePackages(this)
        refreshDynamicImePackages(this)
        main.removeCallbacks(stopwatchTicker)
        main.post(stopwatchTicker)
    }

    override fun onDestroy() {
        main.removeCallbacks(stopwatchTicker)
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()?.trim().orEmpty()
        if (pkg.isEmpty()) return
        val now = System.currentTimeMillis()

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val prev = latestFrontPackage
            // Harvest Gemini latest reply when user leaves Gemini back to another app
            if (prev in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES && pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) {
                harvestGeminiReplyNow(this)
            }
            latestFrontPackage = pkg
        }

        if (pkg in ProtectedAppPolicy.GEMINI_PACKAGES) {
            tryAutoFillPendingGeminiBrief(this)
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastTickMs > 2_500L) {
                lastTickMs = now
                harvestGeminiReplyNow(this)
            }
            return
        }

        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && now - lastTickMs < 2_500L) {
            return
        }
        lastTickMs = now
        evaluateForegroundLock(this, pkg, now)
    }

    private fun evaluateForegroundLock(app: Context, frontPkg: String, nowMs: Long) {
        if (ownUiResumed || frontPkg == app.packageName) return
        if (ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg)) return
        if (frontPkg in detectedImePackages || frontPkg in homePackages) return
        if (NextPrefs.timeModality(app) == TimeModality.LEISURE) return

        val blacklist = NextPrefs.blacklistPackages(app).toSet()
        val hybrid = NextPrefs.bufferHybridPackages(app).toSet()
        val isEnt = frontPkg in blacklist
        val isBuf = frontPkg in hybrid
        if (!isEnt && !isBuf) return

        val policy = RuntimePolicyStore.load(app)
        val dayMode = RuntimePolicyStore.currentDayMode(app, nowMs)
        val dayKey = NextDb.todayKey(nowMs)
        val entTotalSec = UsageStatsCollector.getTodayTotalEntertainmentSec(app)
        val pkgUsedSec = UsageStatsCollector.getTodayPkgSeconds(app, frontPkg)
        val hopSec = A11yUsageStopwatch.getRolling10mEntertainmentHopSec(nowMs)

        val decision = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = frontPkg,
                ownPackage = app.packageName,
                ownUiResumed = ownUiResumed,
                cameraHardwareInUse = ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg),
                isImeOrSystemEssential = ProtectedAppPolicy.isConstitutionalProtected(frontPkg, app.packageName, detectedImePackages),
                isHomeLauncher = frontPkg in homePackages,
                isStudyOrExtraSafe = frontPkg in NextPrefs.studyToolPackages(app) || frontPkg in NextPrefs.extraSafePackages(app),
                isBufferUtility = isBuf,
                isEntertainmentBlacklist = isEnt,
                dayMode = dayMode,
                policy = policy,
                pkgUsedTodaySec = pkgUsedSec,
                entTotalTodaySec = entTotalSec,
                rolling10mEntHopSec = hopSec,
                activePassPkg = NextPrefs.activePassPkg(app),
                activePassUntilMs = NextPrefs.activePassUntilMs(app),
                bufferPassesUsedToday = NextPrefs.bufferPassesUsedToday(app, dayKey),
                sameAppLastPassEndMs = NextPrefs.sameAppLastPassEndMs(app, frontPkg),
                globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(app),
                isRestOrPaused = NextPrefs.timeModality(app) == TimeModality.LEISURE,
                nowMs = nowMs,
            ),
        )

        if (!decision.shouldKickHome && decision.kind != ThreeTierDecisionKind.PROMPT_BUFFER_PASS) return
        if (nowMs - lastKickMs < 2_500L) return
        lastKickMs = nowMs
        if (isEnt) NextPrefs.bumpBlacklistAttempt(app, dayKey)

        val label = UsageStatsCollector.resolveLabel(app.packageManager, frontPkg)
        val gateIntent = Intent(app, BlockGateActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(BlockGateActivity.EXTRA_PKG, frontPkg)
            putExtra(BlockGateActivity.EXTRA_LABEL, label)
            putExtra(BlockGateActivity.EXTRA_REASON, decision.reason)
            putExtra(BlockGateActivity.EXTRA_DECISION_KIND, decision.kind.name)
            putExtra(BlockGateActivity.EXTRA_TIER, decision.tier.code)
        }
        runCatching { app.startActivity(gateIntent) }
    }

    private fun tryAutoFillPendingGeminiBrief(app: Context) {
        val brief = NextPrefs.pendingGeminiBrief(app).trim()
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
                NextPrefs.setPendingGeminiBrief(app, "")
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
        if (node.isEditable && node.text.isNullOrBlank()) return node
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

    private fun harvestGeminiReplyNow(app: Context): String {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return ""
        return try {
            val pkg = root.packageName?.toString()?.trim().orEmpty()
            if (pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) return ""
            val lines = ArrayList<String>()
            val charBudget = intArrayOf(12_000)
            val nodeBudget = intArrayOf(300)
            collectBottomUpLines(root, 0, lines, charBudget, nodeBudget)
            val text = lines.asReversed().joinToString("\n").trim()
            if (text.length >= 6) {
                NextPrefs.setLastGeminiReply(app, text.takeLast(1800))
            }
            text
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
        }
    }

    private fun collectBottomUpLines(
        node: AccessibilityNodeInfo?,
        depth: Int,
        outReverse: ArrayList<String>,
        remainingChars: IntArray,
        remainingNodes: IntArray,
    ) {
        if (node == null || depth > 28 || remainingChars[0] <= 0 || remainingNodes[0] <= 0) return
        remainingNodes[0] -= 1
        if (node.isEditable) return
        val t = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val combined = if (t.isNotBlank()) t else if (desc.length >= 4) desc else ""
        val count = node.childCount.coerceAtMost(60)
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

    private fun refreshDynamicImePackages(context: Context) {
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
            detectedImePackages = imm.enabledInputMethodList.mapNotNull { it.packageName }.toSet()
        }
    }

    companion object {
        @Volatile var instance: AnchorA11yService? = null
        @Volatile var ownUiResumed: Boolean = false
        @Volatile var latestFrontPackage: String? = null
        @Volatile var detectedImePackages: Set<String> = emptySet()

        val GUIDED_VISION_COMPONENT = ComponentName(
            "com.google.android.apps.bard",
            "com.google.android.apps.bard.shellapp.VisualInterpreterShortcutActivity",
        )

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            return enabled.contains(AnchorA11yService::class.java.name)
        }

        fun harvestNow(context: Context): String =
            instance?.harvestGeminiReplyNow(context.applicationContext ?: context)
                ?: NextPrefs.lastGeminiReply(context)

        /**
         * Screenless 1-Tap Gemini Live / Guided Vision launcher:
         * 1) Active Live notification -> return losslessly or fire Screen Share action;
         * 2) Paused Live notification -> resume;
         * 3) Launch `VisualInterpreterShortcutActivity` directly;
         * 4) Fallback to VOICE_COMMAND / Gemini App launch intent.
         */
        fun triggerGuidedVisionShortcut(context: Context): Pair<Boolean, String> {
            val app = context.applicationContext ?: context
            if (AnchorLiveNotifListener.liveNotificationActive) {
                if (!AnchorLiveNotifListener.notifScreenShareActive && AnchorLiveNotifListener.triggerNotificationScreenShare()) {
                    return true to "已直触通知栏「共享屏幕」"
                }
                if (AnchorLiveNotifListener.triggerReturnToActiveLive()) {
                    return true to "已切回进行中的 Gemini Live"
                }
            }
            if (AnchorLiveNotifListener.pausedResumeAvailable && AnchorLiveNotifListener.triggerPausedResume()) {
                return true to "已续连暂停中的 Gemini Live"
            }

            val a11yTargets = runCatching {
                Settings.Secure.getString(app.contentResolver, "accessibility_button_targets")
                    .orEmpty().split(':').map { it.trim() }
            }.getOrDefault(emptyList())
            val customCn = a11yTargets.firstOrNull {
                it.contains("bard", true) || it.contains("googlequicksearchbox", true)
            }?.takeIf { it.contains('/') }?.let { ComponentName.unflattenFromString(it) }
            val cn = customCn ?: GUIDED_VISION_COMPONENT

            val okShortcut = runCatching {
                app.startActivity(
                    Intent(Intent.ACTION_MAIN).apply {
                        addCategory("android.intent.category.ACCESSIBILITY_SHORTCUT_TARGET")
                        component = cn
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
                true
            }.getOrDefault(false)
            if (okShortcut) return true to "已直拉随行视界并装填简报"

            val okDirect = runCatching {
                app.startActivity(
                    Intent().apply {
                        component = cn
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
                true
            }.getOrDefault(false)
            if (okDirect) return true to "已直拉 Gemini Live 快捷入口"

            val okVoice = runCatching {
                app.startActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (okVoice) return true to "已唤起系统语音入口"

            val okApp = runCatching {
                val launch = app.packageManager.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
                    ?: return@runCatching false
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(launch)
                true
            }.getOrDefault(false)
            return if (okApp) true to "已打开 Gemini 并复制简报" else false to "未检测到 Gemini / 随行入口，简报已复制到剪贴板"
        }
    }
}
