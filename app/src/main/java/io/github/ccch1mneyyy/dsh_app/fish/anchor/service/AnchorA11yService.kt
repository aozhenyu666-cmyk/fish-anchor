package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.EnforcerGateActivity
import java.util.ArrayDeque

/**
 * Companion Next v27.2 Accessibility Service:
 * - Preserves constitutional IME / Camera / QR / 2FA / Phone immunity.
 * - Integrates TrailLiveSwitch, 3-tier screen share trigger, Live vs Text time tracking, DraftBaton.
 * - Separates UTILITY_GENTLE (WeChat/Browser: 15m gentle remind only) from GREY_SLIPPERY (B站/知乎/小红书/贴吧: 5m window + title snapshot).
 */
class AnchorA11yService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var lastAutoInjectBriefHash = ""
    private var lastKickMs = 0L
    private var lastTickMs = 0L
    private var lastHelperRefreshMs = 0L
    private var lastGuardianWatchMs = 0L
    private var homePackages: Set<String> = emptySet()
    private var detectedGeminiHelpers: Set<String> = emptySet()
    private var trailLiveSwitch: TrailLiveSwitch? = null
    private var utilityStayPkg = ""
    private var utilityStaySinceMs = 0L
    private val greyScrollTimestamps = HashMap<String, ArrayDeque<Long>>()
    private val greyTitleCache = HashMap<String, String>()
    private val pkgMetaCache = HashMap<String, Pair<Boolean, Boolean>>()
    private var lastContentEventMs = 0L; private var cachedHybridAtMs = 0L; private var cachedHybridPkgs: Set<String> = emptySet()

    private val stopwatchTicker = object : Runnable {
        override fun run() {
            runCatching {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive != false
                if (!interactive) {
                    A11yUsageStopwatch.resetGapOnScreenOff()
                    utilityStaySinceMs = 0L
                } else {
                    val pkg = latestFrontPackage.orEmpty()
                    if (pkg.isNotEmpty() && pkg != packageName) { A11yUsageStopwatch.recordForegroundTick(applicationContext, pkg) }
                    trackLiveVsTextSeconds(applicationContext, pkg)
                    checkBrickEscape(applicationContext, pkg)
                    checkMeditationEscape(applicationContext, pkg)
                    refreshProductiveWorkTimestamp(applicationContext, pkg)
                    checkUtilityGentleReminder(applicationContext, pkg)
                    checkSilentSingleAppFence(applicationContext, pkg)
                }
                val nowWall = System.currentTimeMillis()
                if (nowWall - lastGuardianWatchMs >= 120_000L) {
                    lastGuardianWatchMs = nowWall
                    if (!AnchorGuardianService.isAliveRecent(applicationContext, nowWall)) {
                        ServiceRevivalCoordinator.reviveAllBackgroundMonitors(applicationContext, "a11y_watchdog")
                    }
                }
            }
            main.postDelayed(this, 2_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        trailLiveSwitch = TrailLiveSwitch(this)
        homePackages = resolveInstalledHomePackages(this)
        refreshDynamicImePackages(this)
        refreshDynamicGeminiHelpersIfNeeded(this, true)
        ServiceRevivalCoordinator.reviveAllBackgroundMonitors(applicationContext, "a11y_connected")
        main.removeCallbacks(stopwatchTicker)
        main.post(stopwatchTicker)
    }

    override fun onDestroy() {
        trailLiveSwitch?.cancel()
        main.removeCallbacks(stopwatchTicker)
        if (instance === this) instance = null
        runCatching { RefreezeAlarmReceiver.scheduleGuardianRevive(applicationContext, 5_000L) }
        super.onDestroy()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        runCatching { RefreezeAlarmReceiver.scheduleGuardianRevive(applicationContext, 5_000L) }
        return super.onUnbind(intent)
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        runCatching { handleAccessibilityEventSafe(event) }
            .onFailure { io.github.ccch1mneyyy.dsh_app.fish.anchor.YumaoApplication.recordThrowable(applicationContext, "a11y_event", it) }
    }

    private fun handleAccessibilityEventSafe(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString()?.trim().orEmpty()
        if (pkg.isEmpty()) return
        val now = System.currentTimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (now - lastContentEventMs < 1_500L) return
            if (now - cachedHybridAtMs > 30_000L) { cachedHybridAtMs = now; cachedHybridPkgs = NextPrefs.bufferHybridPackages(this).toSet() }
            if (pkg !in ProtectedAppPolicy.GEMINI_PACKAGES && !ProtectedAppPolicy.isSlipperyGreyPackage(pkg) && pkg !in cachedHybridPkgs) return
            lastContentEventMs = now
        }
        // BUG-08 fix: do NOT refresh lastProductiveWorkMs on arbitrary desktop/WeChat events!
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val prev = latestFrontPackage
            if (prev in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES && pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) {
                harvestGeminiReplyNow(this)
            }
            latestFrontPackage = pkg
            latestGeminiOverlayActive = pkg in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES
            runCatching {
                val testNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(applicationContext)
                val dayMode = RuntimePolicyStore.currentDayMode(applicationContext, testNow)
                GrayscaleDetoxController.syncForContext(
                    applicationContext,
                    pkg,
                    NextPrefs.timeModality(applicationContext),
                    NextPrefs.brickEndsMs(applicationContext) > now,
                    DispatchGovernor.isWindDownOrCurfew(dayMode, testNow),
                )
            }
            checkBrickEscape(applicationContext, pkg)
            checkMeditationEscape(applicationContext, pkg)
            if (prev in JOB_STUDY_WATCH_PACKAGES && pkg in homePackages && !ownUiResumed && !EnforcerGateActivity.isShowing) {
                maybeTriggerLeaveStudyQuickVerify(applicationContext, now)
            }
        }

        if (pkg in ProtectedAppPolicy.GEMINI_PACKAGES) {
            refreshDynamicGeminiHelpersIfNeeded(this, false)
            tryAutoFillPendingGeminiBrief(this)
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastTickMs > 2_000L) {
                lastTickMs = now
                scanLiveSignals(force = false)
                harvestGeminiReplyNow(this)
            }
            return
        }

        // Only cache window titles / scroll churn for the 4 slippery grey-zone apps (never WeChat/pay/IME/camera!)
        if (ProtectedAppPolicy.isSlipperyGreyPackage(pkg) || pkg in NextPrefs.bufferHybridPackages(this)) {
            recordSlipperyGreyEvent(pkg, event, now)
        }

        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && now - lastTickMs < 2_500L) return
        lastTickMs = now
        if (checkSettingsAntiTamper(this, pkg)) return
        evaluateForegroundLock(this, pkg, now)
    }

    private fun trackLiveVsTextSeconds(app: Context, frontPkg: String) {
        val day = NextDb.todayKey()
        val liveOn = LiveHardwareSensor.lastSnapshot.liveOnline || latestGeminiFullscreenLiveUi || latestShareChipActive
        if (liveOn) {
            NextPrefs.addTodayLiveSec(app, day, 2)
            NextPrefs.setGeminiTextStreakSec(app, 0)
        } else if (frontPkg in ProtectedAppPolicy.REAL_GEMINI_INTERACTIVE_PACKAGES) {
            NextPrefs.addTodayGeminiTextSec(app, day, 2)
            NextPrefs.setGeminiTextStreakSec(app, NextPrefs.geminiTextStreakSec(app) + 2)
        }
    }

    private fun checkUtilityGentleReminder(app: Context, frontPkg: String) {
        if (!ProtectedAppPolicy.isUtilityGentlePackage(frontPkg)) {
            utilityStayPkg = ""
            utilityStaySinceMs = 0L
            return
        }
        val now = System.currentTimeMillis()
        if (frontPkg != utilityStayPkg) {
            utilityStayPkg = frontPkg
            utilityStaySinceMs = now
            return
        }
        if (utilityStaySinceMs > 0L && now - utilityStaySinceMs >= 15 * 60_000L) {
            val lastWarn = NextPrefs.utilityIdleWarnedAtMs(app, frontPkg)
            if (now - lastWarn >= 20 * 60_000L && NextPrefs.timeModality(app) == TimeModality.WORK) {
                NextPrefs.setUtilityIdleWarnedAtMs(app, frontPkg, now)
                val label = UsageStatsCollector.resolveLabel(app.packageManager, frontPkg)
                RefreezeAlarmReceiver.postNotification(app, 7209, "$label 已停留 15 分钟", "办完正事记得回「此刻」继续推进主线（不硬锁）", "p01")
            }
        }
    }

    private fun recordSlipperyGreyEvent(pkg: String, event: AccessibilityEvent, nowMs: Long) {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED || event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val q = greyScrollTimestamps.getOrPut(pkg) { ArrayDeque() }
            q.addLast(nowMs)
            while (q.isNotEmpty() && nowMs - q.first() > 90_000L) q.removeFirst()
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val title = event.text.joinToString(" ") { it?.toString().orEmpty() }.trim().take(180)
            if (title.isNotBlank()) greyTitleCache[pkg] = title
        }
    }

    private fun refreshProductiveWorkTimestamp(app: Context, frontPkg: String) {
        val slot = NextDb.get(app).getActiveSlot()
        val liveOn = LiveHardwareSensor.lastSnapshot.liveOnline || latestGeminiFullscreenLiveUi || latestShareChipActive
        val inStudyApp = frontPkg.isNotBlank() && frontPkg in NextPrefs.studyToolPackages(app)
        if (slot.status == "RUNNING" || liveOn || inStudyApp) {
            NextPrefs.setLastProductiveWorkMs(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(app))
        }
    }

    private fun checkBrickEscape(app: Context, frontPkg: String) {
        if (ownUiResumed || EnforcerGateActivity.isShowing || frontPkg == app.packageName) return
        val wallNow = System.currentTimeMillis()
        val ends = NextPrefs.brickEndsMs(app)
        if (ends <= wallNow) return
        val state = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrickStateSnapshot(
            active = true, endsMs = ends,
            emergencyUsed = NextPrefs.brickEmergencyUsed(app),
            emergencyEndsMs = NextPrefs.brickEmergencyEndsMs(app),
            reason = NextPrefs.brickReason(app),
        )
        if (!io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OffscreenBrickEngine.isBlockedNow(state, wallNow)) return
        if (LiveHardwareSensor.lastSnapshot.inPhoneCall || ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg) || frontPkg in detectedImePackages || frontPkg in ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES) return
        if (wallNow - lastKickMs < 1_800L) return
        lastKickMs = wallNow
        EnforcerGateActivity.launchMode(
            app,
            mode = EnforcerGateActivity.MODE_OFFSCREEN_BRICK, label = "强制离屏",
            reason = state.reason.ifBlank { "把手机扣在桌上，喝水 / 走动 / 拿纸笔" },
        )
    }

    private fun checkMeditationEscape(app: Context, frontPkg: String) {
        if (ownUiResumed || EnforcerGateActivity.isShowing || frontPkg == app.packageName) return
        val now = System.currentTimeMillis()
        val ends = NextPrefs.meditationEndsMs(app)
        if (ends <= now || now < NextPrefs.meditationEmergencyEndsMs(app)) return
        if (LiveHardwareSensor.lastSnapshot.inPhoneCall || ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg) ||
            frontPkg in detectedImePackages || frontPkg in ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES) return
        if (now - lastKickMs < 1_800L) return
        lastKickMs = now
        val remSec = ((ends - now) / 1000L).toInt().coerceAtLeast(10)
        EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_FORCED_MEDITATION, label = "强制静心", reason = "闭眼完成这轮呼吸调整，切出自动拉回", durationSec = remSec)
    }

    private fun snapshotGreyTitle(pkg: String): String {
        val noise = Regex("(蓝心小V|时钟天气组件|系统桌面|状态栏|电量|Wi-Fi|移动数据|通知中心|\\b\\d{1,2}:\\d{2}\\b)")
        val cached = greyTitleCache[pkg].orEmpty()
        val live = if (latestFrontPackage == pkg) captureCurrentScreenNow().take(240) else ""
        val raw = live.ifBlank { cached }
        val cleanParts = raw.split(Regex("[\\r\\n]+|\\s{2,}"))
            .map { it.replace(noise, "").trim() }
            .filter { it.length >= 2 }
            .distinct()
        val firstClean = cleanParts.firstOrNull().orEmpty().take(36)
        return firstClean.ifBlank { "检测到滑坡切入" }
    }

    private fun checkSilentSingleAppFence(app: Context, frontPkg: String) {
        if (ownUiResumed || EnforcerGateActivity.isShowing) {
            NextPrefs.setSilentFenceSinceMs(app, 0L)
            return
        }
        val slot = NextDb.get(app).getActiveSlot()
        if (slot.status != "RUNNING" || slot.postureMode != "SILENT_SINGLE_APP" || slot.boundPkg.isBlank()) {
            NextPrefs.setSilentFenceSinceMs(app, 0L)
            return
        }
        val safe = frontPkg == slot.boundPkg || frontPkg == app.packageName ||
            frontPkg in detectedImePackages || ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg) ||
            frontPkg in ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES
        if (safe) {
            NextPrefs.setSilentFenceSinceMs(app, 0L)
            return
        }
        val now = System.currentTimeMillis()
        val since = NextPrefs.silentFenceSinceMs(app)
        if (since <= 0L) {
            NextPrefs.setSilentFenceSinceMs(app, now)
            return
        }
        val outSec = ((now - since) / 1000L).toInt()
        val policy = RuntimePolicyStore.load(app)
        val dec = DispatchGovernor.shouldTriggerSilentFence(
            outOfTargetSec = outSec, thresholdSec = policy.liveDropThresholdSec,
            inPhoneCall = LiveHardwareSensor.lastSnapshot.inPhoneCall,
            cameraInUse = ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg),
            screenOff = false,
        )
        if (dec.allowed && now - lastKickMs >= 2_500L) {
            lastKickMs = now
            EnforcerGateActivity.launchMode(
                app,
                mode = EnforcerGateActivity.MODE_SILENT_FENCE, pkg = slot.boundPkg,
                label = UsageStatsCollector.resolveLabel(app.packageManager, slot.boundPkg),
                reason = "静默围栏：离开目标 App 已满 ${outSec}s，点按钮一键回归。",
            )
        }
    }

    private fun maybeTriggerLeaveStudyQuickVerify(app: Context, wallNow: Long) {
        if (NextPrefs.timeModality(app) != TimeModality.WORK) return
        val testNow = TestClock.nowMs(app, wallNow)
        val dm = RuntimePolicyStore.currentDayMode(app, testNow)
        if (!dm.isBusyWindow || VitalityAndEnergyEngine.isL0Active(NextPrefs.l0RecoveryUntilMs(app), testNow)) return
        if (NextDb.get(app).getActiveSlot().status == "RUNNING") return
        if (wallNow - NextPrefs.lastVerifyWallMs(app) < 45 * 60_000L || wallNow - NextPrefs.lastNonSliceVerifyMs(app) < 25 * 60_000L) return
        NextPrefs.setLastNonSliceVerifyMs(app, wallNow)
        EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_MICRO_PING, label = "离场快验", reason = "刚离开求职/学习应用 · 10 秒快验：写下刚推进的具体对象或产出（有效 +4 分）")
    }

    private fun evaluateForegroundLock(app: Context, frontPkg: String, nowMs: Long) {
        if (ownUiResumed || EnforcerGateActivity.isShowing || frontPkg == app.packageName) return
        if (ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg)) return
        if (frontPkg in detectedImePackages || frontPkg in homePackages) return
        if (NextPrefs.timeModality(app) == TimeModality.LEISURE) return

        val slot = NextDb.get(app).getActiveSlot()
        val blacklist = NextPrefs.blacklistPackages(app).toSet()
        val hybrid = NextPrefs.bufferHybridPackages(app).toSet()
        val isEnt = frontPkg in blacklist
        val isBuf = frontPkg in hybrid

        // P0 system framework immunity: never mis-block system UI, dual-app plugin, nav or headless services (cached)
        val (isSysFlag, hasLauncher) = pkgMetaCache.getOrPut(frontPkg) {
            val sys = runCatching { (app.packageManager.getApplicationInfo(frontPkg, 0).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 }.getOrDefault(false)
            val lch = runCatching { app.packageManager.getLaunchIntentForPackage(frontPkg) != null }.getOrDefault(false)
            sys to lch
        }
        if (ProtectedAppPolicy.isSystemFrameworkPackage(frontPkg, isSysFlag, hasLauncher) && !isEnt && !isBuf) return

        // OUTDOOR_VOICE mode: allow maps/transit/pay/camera/phone/voice, block entertainment & feeds
        if (slot.status == "RUNNING" && slot.postureMode == "OUTDOOR_VOICE") {
            if (frontPkg in NextPrefs.DEFAULT_OUTDOOR_ALLOW_PACKAGES) return
            if (!isEnt && !isBuf) return
        }

        // Hybrid 6m research pass active
        if (NextPrefs.hybridResearchPkg(app) == frontPkg && nowMs < NextPrefs.hybridResearchUntilMs(app)) { return }

        val evalNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(app, nowMs)
        val policy = RuntimePolicyStore.load(app)
        val isConstitutional = ProtectedAppPolicy.isConstitutionalProtected(frontPkg, app.packageName, detectedImePackages)
        val isStudyOrExtra = frontPkg in NextPrefs.studyToolPackages(app) || frontPkg in NextPrefs.extraSafePackages(app)
        val isGentle = ProtectedAppPolicy.isUtilityGentlePackage(frontPkg)
        val isUnclassified = !isEnt && !isBuf && !isStudyOrExtra && !isGentle && !isConstitutional
        if (isConstitutional || isStudyOrExtra || isGentle) return
        if (isUnclassified && !policy.defaultStrictClassify) return

        val dayMode = RuntimePolicyStore.currentDayMode(app, evalNow)
        val dayKey = NextDb.todayKey(evalNow)
        val dailyGoalReached = NextPrefs.completedFullBlocksToday(app, dayKey) >= policy.dailyTargetSlots
        val diaryBlocked = isEnt && DispatchGovernor.isDiaryCheckinRequiredNow(evalNow, NextPrefs.diaryDoneDay(app) == dayKey, policy.diaryCheckinMinute)
        val entTotalSec = UsageStatsCollector.getTodayTotalEntertainmentSec(app)
        val hdPkg = ProtectedAppPolicy.isHighDopaminePackage(frontPkg)
        val hdTodaySec = if (hdPkg) UsageStatsCollector.getTodayHighDopamineSec(app, evalNow) else 0
        val pkgUsedSec = UsageStatsCollector.getTodayPkgSeconds(app, frontPkg)
        val hopSec = A11yUsageStopwatch.getRolling10mEntertainmentHopSec(nowMs)

        val decision = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = frontPkg, ownPackage = app.packageName, ownUiResumed = ownUiResumed,
                cameraHardwareInUse = ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg),
                isImeOrSystemEssential = isConstitutional, isHomeLauncher = frontPkg in homePackages, isStudyOrExtraSafe = isStudyOrExtra,
                isUtilityGentle = isGentle, isBufferUtility = isBuf, isEntertainmentBlacklist = isEnt,
                isUnclassifiedThirdParty = isUnclassified, isHighDopaminePkg = hdPkg, highDopamineTodaySec = hdTodaySec,
                diaryCheckinBlocked = diaryBlocked, dayMode = dayMode, policy = policy, pkgUsedTodaySec = pkgUsedSec,
                entTotalTodaySec = entTotalSec, rolling10mEntHopSec = hopSec,
                activePassPkg = NextPrefs.activePassPkg(app),
                activePassUntilMs = NextPrefs.activePassUntilMs(app),
                bufferPassesUsedToday = NextPrefs.bufferPassesUsedToday(app, dayKey),
                sameAppLastPassEndMs = NextPrefs.sameAppLastPassEndMs(app, frontPkg),
                globalRedeemCooldownUntilMs = NextPrefs.globalRedeemCooldownUntilMs(app),
                isRestOrPaused = NextPrefs.timeModality(app) == TimeModality.LEISURE,
                dailyGoalReached = dailyGoalReached,
                nowMs = evalNow,
            ),
        )

        if (decision.kind == ThreeTierDecisionKind.HARD_BLOCK_DIARY_PENDING) {
            if (nowMs - lastKickMs < 2_500L) return
            lastKickMs = nowMs
            runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
            EnforcerGateActivity.launchMode(app, EnforcerGateActivity.MODE_DIARY_CHECKIN, label = "今朝日记", reason = decision.reason)
            return
        }

        if (!decision.shouldKickHome && decision.kind != ThreeTierDecisionKind.PROMPT_BUFFER_PASS) return
        if (nowMs - lastKickMs < 2_500L) return
        lastKickMs = nowMs
        if (decision.shouldKickHome) runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
        if (isEnt) NextPrefs.bumpBlacklistAttempt(app, dayKey)
        val greyTitle = if (isBuf) snapshotGreyTitle(frontPkg) else ""

        EnforcerGateActivity.launchMode(
            context = app, mode = EnforcerGateActivity.MODE_HARD_BLOCK, pkg = frontPkg,
            label = UsageStatsCollector.resolveLabel(app.packageManager, frontPkg),
            reason = when {
                isUnclassified -> "新发现未分类应用 · 请一击归类后再使用\n（${decision.reason}）"
                greyTitle.isNotBlank() -> "${decision.reason}\n当前：$greyTitle"
                else -> decision.reason
            },
            isHybrid = decision.tier == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LockTier.BUFFER_TIMED,
            isUnclassified = isUnclassified,
        )
    }

    private fun tryAutoFillPendingGeminiBrief(app: Context) {
        val brief = NextPrefs.pendingGeminiBrief(app).trim()
        if (brief.isEmpty()) return
        val hash = brief.hashCode().toString()
        if (hash == lastAutoInjectBriefHash) return
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        try {
            if (root.packageName?.toString()?.trim() !in ProtectedAppPolicy.GEMINI_PACKAGES) return
            val edit = findEmptyEditableNode(root) ?: return
            val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, brief) }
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
                if (hit !== ch) { @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() } }
                return hit
            }
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { ch.recycle() }
        }
        return null
    }

    /** High-capacity bottom-up screen text harvest (>= 28,000 chars / 420 nodes). */
    private fun collectScreenTextForHarvest(maxChars: Int = 28_000, maxNodes: Int = 420): String {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return ""
        return try {
            val lines = ArrayList<String>()
            val charBudget = intArrayOf(maxChars)
            val nodeBudget = intArrayOf(maxNodes)
            collectBottomUpLines(root, 0, lines, charBudget, nodeBudget)
            val joined = lines.asReversed().joinToString("\n").trim()
            latestShareChipActive = joined.contains("正在共享屏幕") || joined.contains("Stop sharing", true) || joined.contains("停止共享")
            joined
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
        }
    }

    private fun harvestGeminiReplyNow(app: Context): String {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return ""
        val pkg = root.packageName?.toString()?.trim().orEmpty()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 33) runCatching { root.recycle() }
        if (pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) return ""
        val text = collectScreenTextForHarvest()
        if (text.length >= 6) {
            NextPrefs.setLastGeminiReply(app, text.takeLast(8_000))
            val parsed = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser.extractLatestNaturalReply(text)
            if (parsed != null && parsed.fingerprint != NextPrefs.lastDismissedGeminiHash(app)) {
                NextPrefs.setPendingGeminiHarvestJson(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson.encode(parsed.toMap()))
            }
        }
        return text
    }

    private fun checkSettingsAntiTamper(app: Context, frontPkg: String): Boolean {
        if (!NextPrefs.settingsAntiTamperEnabled(app) || ownUiResumed || EnforcerGateActivity.isShowing) return false
        if (frontPkg !in SETTINGS_TAMPER_PACKAGES) return false
        val maintActive = System.currentTimeMillis() < NextPrefs.antiTamperMaintenanceUntilMs(app)
        if (maintActive) return false
        val text = collectScreenTextForHarvest(maxChars = 2_400, maxNodes = 80)
        if (!isSettingsTamperTarget(frontPkg, text.lines(), maintActive)) return false
        main.post {
            runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
            runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
            EnforcerGateActivity.launchMode(
                app,
                mode = EnforcerGateActivity.MODE_A11Y_REPAIR, label = "防篡改保护", reason = "已拦截强停/停用/卸载操作。如需调整权限，请先回「权限中心」开启 3 分钟维护窗。",
            )
        }
        return true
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

    private fun refreshDynamicGeminiHelpersIfNeeded(app: Context, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastHelperRefreshMs < 60_000L && detectedGeminiHelpers.isNotEmpty()) return
        lastHelperRefreshMs = now
        val helpers = LinkedHashSet<String>()
        listOf("assistant", "voice_interaction_service", "voice_recognition_service", "accessibility_button_targets").forEach { k ->
            runCatching {
                Settings.Secure.getString(app.contentResolver, k).orEmpty().split(':').forEach { entry ->
                    val pkg = entry.trim().substringBefore('/')
                    if (pkg.contains('.') && pkg != app.packageName) helpers.add(pkg)
                }
            }
        }
        detectedGeminiHelpers = helpers
    }

    private fun scanLiveSignals(force: Boolean) {
        val txt = if (force) collectScreenTextForHarvest(4_000, 120) else runCatching { collectScreenTextForHarvest(2_000, 80) }.getOrDefault("")
        latestShareChipActive = txt.contains("正在共享屏幕") || txt.contains("Stop sharing", true) || txt.contains("停止共享")
        latestGeminiFullscreenLiveUi = txt.contains("结束 Live", true) || txt.contains("End Live", true) ||
            ((txt.contains("静音") || txt.contains("Mute", true)) && (txt.contains("共享屏幕") || txt.contains("暂停") || txt.contains("Live", true)))
        if (txt.isNotBlank()) scanGeminiOutputForDispatchOrder(txt)
    }

    private fun scanGeminiOutputForDispatchOrder(fullText: String) {
        if (fullText.contains("[YUMAO_VERDICT|") || fullText.contains("【语锚调度】") || fullText.contains("【语锚指令】")) {
            latestHarvestedDirective = fullText.lines()
                .lastOrNull { it.contains("[YUMAO_VERDICT|") || it.contains("【语锚调度】") || it.contains("【语锚指令】") }
                .orEmpty().take(320)
        }
    }

    private fun resolveInstalledHomePackages(context: Context): Set<String> = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val pm = context.packageManager
        val list = if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        else @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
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
        @Volatile var ownUiResumed = false
        @Volatile var latestFrontPackage: String? = null
        @Volatile var detectedImePackages: Set<String> = emptySet()
        @Volatile var latestShareChipActive = false
        @Volatile var latestGeminiOverlayActive = false
        @Volatile var latestGeminiFullscreenLiveUi = false
        @Volatile var latestHarvestedDirective = ""

        val GUIDED_VISION_COMPONENT = ComponentName(
            "com.google.android.apps.bard",
            "com.google.android.apps.bard.shellapp.VisualInterpreterShortcutActivity",
        )

        fun armLiveHandoff(marker: String) {
            instance?.main?.post { instance?.trailLiveSwitch?.arm(marker) }
        }

        fun onInstantLiveDrop(context: Context) {
            val svc = instance ?: return
            svc.main.post { svc.scanLiveSignals(force = true) }
        }

        fun triggerScreenShareNow(context: Context): Pair<Boolean, String> {
            val app = context.applicationContext ?: context
            if (AnchorLiveNotifListener.triggerNotificationScreenShare()) { return true to "已通过通知栏直触「共享屏幕」" }
            return triggerGuidedVisionShortcut(app)
        }

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            val cr = context.contentResolver
            if (runCatching { Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0) }.getOrDefault(0) != 1) return false
            val enabled = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val cn = ComponentName(context, AnchorA11yService::class.java)
            val items = enabled.split(':').map { it.trim() }
            return cn.flattenToString() in items || cn.flattenToShortString() in items
        }

        fun harvestNow(context: Context): String =
            instance?.harvestGeminiReplyNow(context.applicationContext ?: context) ?: NextPrefs.lastGeminiReply(context)

        /** On-demand screen text reader for any foreground screen. */
        fun captureCurrentScreenNow(): String =
            instance?.collectScreenTextForHarvest().orEmpty()

        fun recentGreySwitchCount45m(nowMs: Long = System.currentTimeMillis()): Int {
            val svc = instance ?: return 0
            return svc.greyScrollTimestamps.values.sumOf { dq -> dq.count { nowMs - it <= 45 * 60_000L } }
        }

        val JOB_STUDY_WATCH_PACKAGES: Set<String> = setOf(
            "com.hpbr.bosszhipin", "com.tencent.androidqqmail", "com.netease.mail",
            "com.microsoft.office.outlook", "com.google.android.gm", "md.obsidian",
        )

        val SETTINGS_TAMPER_PACKAGES: Set<String> = setOf(
            "com.android.settings",
            "com.vivo.permissionmanager",
            "com.iqoo.secure",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
        )

        private val OWN_APP_SIGNATURES = listOf("伴生", "语锚", "fish.anchor")
        private val TAMPER_KEYWORDS = listOf("强行停止", "停用", "卸载", "禁用", "关闭服务", "取消激活", "force stop", "uninstall")

        fun isSettingsTamperTarget(frontPkg: String, windowTexts: List<String>, maintenanceWindowActive: Boolean): Boolean {
            if (maintenanceWindowActive || frontPkg.trim() !in SETTINGS_TAMPER_PACKAGES) return false
            val joined = windowTexts.joinToString("\n")
            if (joined.isBlank()) return false
            val hitsOwn = OWN_APP_SIGNATURES.any { joined.contains(it, ignoreCase = true) }
            val hitsAction = TAMPER_KEYWORDS.any { joined.contains(it, ignoreCase = true) }
            return hitsOwn && hitsAction
        }

        fun triggerGuidedVisionShortcut(context: Context): Pair<Boolean, String> {
            val app = context.applicationContext ?: context
            if (AnchorLiveNotifListener.liveNotificationActive) {
                if (!AnchorLiveNotifListener.notifScreenShareActive && AnchorLiveNotifListener.triggerNotificationScreenShare()) {
                    return true to "已直触通知栏「共享屏幕」"
                }
                if (AnchorLiveNotifListener.triggerReturnToActiveLive()) return true to "已切回进行中的 Gemini Live"
            }
            if (AnchorLiveNotifListener.pausedResumeAvailable && AnchorLiveNotifListener.triggerPausedResume()) {
                return true to "已续连暂停中的 Gemini Live"
            }
            val a11yTargets = runCatching {
                Settings.Secure.getString(app.contentResolver, "accessibility_button_targets").orEmpty().split(':').map { it.trim() }
            }.getOrDefault(emptyList())
            val cn = a11yTargets.firstOrNull { it.contains("bard", true) || it.contains("googlequicksearchbox", true) }
                ?.takeIf { it.contains('/') }?.let { ComponentName.unflattenFromString(it) } ?: GUIDED_VISION_COMPONENT

            val okShortcut = runCatching {
                app.startActivity(Intent(Intent.ACTION_MAIN).apply {
                    addCategory("android.intent.category.ACCESSIBILITY_SHORTCUT_TARGET")
                    component = cn; addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }); true
            }.getOrDefault(false)
            if (okShortcut) return true to "已直拉随行视界并装填简报"

            val okDirect = runCatching {
                app.startActivity(Intent().apply { component = cn; addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }); true
            }.getOrDefault(false)
            if (okDirect) return true to "已直拉 Gemini Live 快捷入口"

            val okVoice = runCatching { app.startActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
            if (okVoice) return true to "已唤起系统语音入口"

            val okApp = runCatching {
                val launch = app.packageManager.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE) ?: return@runCatching false
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); app.startActivity(launch); true
            }.getOrDefault(false)
            return if (okApp) true to "已打开 Gemini 并复制简报" else false to "未检测到 Gemini 入口，简报已复制到剪贴板"
        }
    }
}
