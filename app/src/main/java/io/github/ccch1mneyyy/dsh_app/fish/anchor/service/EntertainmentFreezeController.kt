package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveLockContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveLockDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * OS-level pure-entertainment suspension controller via Shizuku (`pm suspend --user 0`).
 * Never suspends any constitutional protected package (Gemini, WeChat, Alipay, Browsers, Netdisk, Camera, Proxies).
 * Gracefully degrades to companion mode if Shizuku is offline.
 */
object EntertainmentFreezeController {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoFreezeWorker").apply { isDaemon = true }
    }

    @Volatile var lastStatus: String = "待检查"
        private set
    @Volatile var isTempUnfrozen: Boolean = false
        private set

    fun isShizukuReady(): Pair<Boolean, String> = ShizukuProbeClient.checkStatus()

    fun openShizukuApp(context: Context): Boolean {
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(ProtectedAppPolicy.SHIZUKU_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun listInstalledThirdPartyPackages(context: Context): List<String> {
        val pm = context.packageManager
        val apps = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrNull() ?: return emptyList()
        return apps.asSequence()
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .map { it.packageName }
            .filter { it != context.packageName }
            .distinct()
            .sorted()
            .toList()
    }

    fun freezeBlacklist(context: Context, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        if (!YumaoPrefs.shizukuFreezeEnabled(app)) {
            lastStatus = "冻结总开关未开启（伴侣模式）"
            onDone?.invoke(false, lastStatus)
            return
        }
        val (ready, stateCode) = isShizukuReady()
        if (!ready) {
            lastStatus = if (stateCode == "shizuku_offline") "Shizuku 未启动（伴侣模式运行中）" else "Shizuku 未授权"
            onDone?.invoke(false, lastStatus)
            return
        }
        val targets = FocusArbiterEngine.sanitizeTier3OnlyFreezeTargets(
            blacklistPackages = YumaoPrefs.blacklistPackages(app),
            lifeUtilityPackages = YumaoPrefs.lifeUtilityPackages(app),
            studyWorkPackages = YumaoPrefs.studyToolPackages(app),
            extraSafePackages = YumaoPrefs.extraSafePackages(app),
            ownPackage = app.packageName,
        )
        if (targets.isEmpty()) {
            lastStatus = "娱乐黑名单为空"
            onDone?.invoke(false, lastStatus)
            return
        }
        exec.execute {
            val cmd = ProtectedAppPolicy.buildSuspendShellCmd(targets)
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, cmd)
            val ok = out != null && out.contains("SUSPENDED:")
            if (ok) {
                isTempUnfrozen = false
                YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
                YumaoPrefs.clearActiveBreakDeclaration(app)
            }
            lastStatus = if (ok) "已静默冻结 ${targets.size} 个娱乐软件 ($reason)" else "冻结未完成 ($detail)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    /**
     * Grants temporary unfreeze (`minutes`, bounded 1..45), pre-checking Shizuku online FIRST,
     * setting `setAlarmClock` exact refreeze, and storing `temp_unfreeze_until_wall_ms`.
     */
    /**
     * Unfreezes ONLY ONE declared entertainment package (`targetPkg`) while suspending all other
     * blacklisted packages when Shizuku is online, or tracks the declaration + timer cleanly
     * in Companion Mode when Shizuku is offline.
     */
    fun isPackageSystemSuspended(context: Context, pkg: String): Boolean {
        if (pkg.isBlank()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { context.packageManager.isPackageSuspended(pkg) }.getOrDefault(false)
        } else {
            false
        }
    }

    fun tempUnfreezeSingleAppForMinutes(
        context: Context,
        targetPkg: String,
        targetLabel: String,
        minutes: Int,
        purpose: String,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        if (ProtectedAppPolicy.isConstitutionalProtected(targetPkg, app.packageName, YumaoPrefs.extraSafePackages(app))) {
            // Protected apps are never frozen, still record break timer cleanly
        }
        val safeMin = minutes.coerceIn(1, 45)
        val now = System.currentTimeMillis()
        val untilWall = now + safeMin * 60_000L
        YumaoPrefs.setActiveBreakDeclaration(app, targetPkg, targetLabel, purpose, now)
        YumaoPrefs.setTempUnfreezeUntilWallMs(app, untilWall)
        RefreezeAlarmReceiver.scheduleRefreezeAlarm(app, untilWall)

        fun rollbackUnfreezeDeclaration(reasonMsg: String) {
            YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
            YumaoPrefs.clearActiveBreakDeclaration(app)
            RefreezeAlarmReceiver.cancelRefreezeAlarm(app)
            isTempUnfrozen = false
            lastStatus = reasonMsg
            onDone?.invoke(false, reasonMsg)
        }

        val (ready, _) = isShizukuReady()
        if (!ready) {
            if (isPackageSystemSuspended(app, targetPkg)) {
                rollbackUnfreezeDeclaration("Shizuku 已掉线，系统仍冻结着 $targetLabel（积分未扣，请先打开 Shizuku 激活后再放行）")
                return
            }
            isTempUnfrozen = true
            lastStatus = "伴侣模式放风 ${safeMin}m：仅限 $targetLabel（$purpose）"
            onDone?.invoke(true, lastStatus)
            return
        }

        val allTargets = FocusArbiterEngine.sanitizeTier3OnlyFreezeTargets(
            blacklistPackages = YumaoPrefs.blacklistPackages(app),
            lifeUtilityPackages = YumaoPrefs.lifeUtilityPackages(app),
            studyWorkPackages = YumaoPrefs.studyToolPackages(app),
            extraSafePackages = YumaoPrefs.extraSafePackages(app),
            ownPackage = app.packageName,
        )
        val otherTargets = allTargets.filterNot { it == targetPkg }
        exec.execute {
            var (out, detail) = ShizukuProbeClient.runShellCommand(
                app,
                ProtectedAppPolicy.buildUnsuspendShellCmd(listOf(targetPkg)),
            )
            var ok = out != null && (out.contains("UNSUSPENDED:") || out.contains("NO_TARGETS"))
            if (isPackageSystemSuspended(app, targetPkg)) {
                val retry = ShizukuProbeClient.runShellCommand(
                    app,
                    "cmd package unsuspend --user 0 \"$targetPkg\" 2>&1; pm unsuspend --user 0 \"$targetPkg\" 2>&1; echo UNSUSPENDED:\"$targetPkg\"",
                )
                out = retry.first
                detail = retry.second
                ok = out != null && out.contains("UNSUSPENDED:") && !isPackageSystemSuspended(app, targetPkg)
            }
            if (YumaoPrefs.shizukuFreezeEnabled(app) && otherTargets.isNotEmpty()) {
                ShizukuProbeClient.runShellCommand(app, ProtectedAppPolicy.buildSuspendShellCmd(otherTargets))
            }
            if (ok && !isPackageSystemSuspended(app, targetPkg)) {
                isTempUnfrozen = true
                lastStatus = "单App放风 ${safeMin}m：仅解冻 $targetLabel（其余黑名单保持灰显，$purpose）"
                onDone?.invoke(true, lastStatus)
            } else {
                val snippet = out?.replace('\n', ' ')?.trim()?.take(80).orEmpty()
                val diag = ShizukuProbeClient.diagnosticSummary()
                val errSuffix = if (snippet.isNotBlank()) "$diag · $snippet" else diag
                rollbackUnfreezeDeclaration("系统解冻 $targetLabel 失败，积分未扣（$errSuffix）")
            }
        }
    }

    fun tempUnfreezeForMinutes(
        context: Context,
        minutes: Int,
        reason: String,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val (ready, code) = isShizukuReady()
        if (!ready) {
            lastStatus = if (code == "shizuku_offline") "Shizuku 已掉线，请先激活 Shizuku 再执行放行" else "Shizuku 未授权"
            onDone?.invoke(false, lastStatus)
            return
        }
        val safeMin = minutes.coerceIn(1, 45)
        val targets = FocusArbiterEngine.sanitizeTier3OnlyFreezeTargets(
            blacklistPackages = YumaoPrefs.blacklistPackages(app),
            lifeUtilityPackages = YumaoPrefs.lifeUtilityPackages(app),
            studyWorkPackages = YumaoPrefs.studyToolPackages(app),
            extraSafePackages = YumaoPrefs.extraSafePackages(app),
            ownPackage = app.packageName,
        )
        val untilWall = System.currentTimeMillis() + safeMin * 60_000L
        exec.execute {
            val cmd = ProtectedAppPolicy.buildUnsuspendShellCmd(targets)
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, cmd)
            val ok = out != null && (out.contains("UNSUSPENDED:") || out.contains("NO_TARGETS"))
            if (ok) {
                isTempUnfrozen = true
                YumaoPrefs.setTempUnfreezeUntilWallMs(app, untilWall)
                RefreezeAlarmReceiver.scheduleRefreezeAlarm(app, untilWall)
                lastStatus = "已临时放风 ${safeMin} 分钟，闹钟到点自动复冻 ($reason)"
            } else {
                lastStatus = "临时放行执行失败 ($detail)"
            }
            onDone?.invoke(ok, lastStatus)
        }
    }

    /**
     * V26.12.0 Real Dynamic Reward Redemption (Busy vs Idle ratio + global anti-stacking cooldown)
     * Atomically verifies quota, unsuspends via Shizuku if needed (0 deduction on failure),
     * deducts time-bank cost, arms exact refreeze alarm, dismisses overlays, AND LAUNCHES THE APP.
     */
    fun redeemAndLaunchApp(
        context: Context,
        targetPkg: String,
        targetLabel: String,
        requestedPassMin: Int,
        purpose: String = "兑换放风",
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val policy = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(app)
        val dayMode = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, now)
        val blSet = YumaoPrefs.blacklistPackages(app).toSet()
        val entTodaySec = maxOf(
            A11yUsageStopwatch.getTodayTotalEntertainmentSec(app, blSet, now),
            (YumaoDb.get(app).summarizeDays(1).firstOrNull()?.entertainmentMin ?: 0) * 60,
        )
        val quote = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardRedemptionEngine.quote(
            requestedPassMin = requestedPassMin,
            currentBankMin = YumaoPrefs.breakBankBalanceMin(app),
            dayMode = dayMode,
            policy = policy,
            entTotalTodaySec = entTodaySec,
            globalRedeemCooldownUntilMs = YumaoPrefs.globalRedeemCooldownUntilWallMs(app),
            nowMs = now,
        )
        if (!quote.allowed) {
            onDone?.invoke(false, quote.rejectReason)
            return
        }
        tempUnfreezeSingleAppForMinutes(
            context = app,
            targetPkg = targetPkg,
            targetLabel = targetLabel,
            minutes = quote.grantedPassMin,
            purpose = "$purpose · ${quote.rateLabel}",
        ) { ok, msg ->
            if (!ok) {
                onDone?.invoke(false, msg)
                return@tempUnfreezeSingleAppForMinutes
            }
            YumaoPrefs.addBreakBankMinutes(app, -quote.bankCostMin)
            YumaoDb.get(app).logDispatchEvent(
                channel = "reward_redeem",
                target = targetLabel,
                outcome = DispatchOutcome.COMPLETED,
                durationSec = quote.grantedPassMin * 60,
                bankDeltaMin = -quote.bankCostMin,
                verdictText = "兑换成功：扣 ${quote.bankCostMin}m → 放行 ${quote.grantedPassMin}m（${quote.rateLabel}）",
                nowWallMs = now,
            )
            // Dismiss guard overlays and ACTUALLY launch the target app immediately!
            WindowOverlayGuard.dismissGuardLockOverlays()
            val launch = app.packageManager.getLaunchIntentForPackage(targetPkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val launched = if (launch != null) runCatching { app.startActivity(launch); true }.getOrDefault(false) else false
            val launchSuffix = if (launched) "，已直接打开 $targetLabel" else "，现在可自行打开 $targetLabel"
            onDone?.invoke(true, "兑换生效：扣 ${quote.bankCostMin}m 获 ${quote.grantedPassMin}m（到点后停滞 ${quote.cooldownAfterMin}m）$launchSuffix")
        }
    }

    fun checkAndEnforceOverdueRefreeze(context: Context) {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val until = YumaoPrefs.tempUnfreezeUntilWallMs(app)
        if (until > 0L && now >= until) {
            val prevPkg = YumaoPrefs.activeBreakPkg(app)
            val prevLabel = YumaoPrefs.activeBreakLabel(app).ifBlank { "限时应用" }
            val prevPassType = YumaoPrefs.activePassType(app)
            val prevKeyword = YumaoPrefs.activeScoutingKeyword(app)
            if (prevPkg.isNotBlank() && prevPkg != "*") {
                YumaoPrefs.setLastTier2AppPassEndMs(app, prevPkg, now)
            }
            // V26.12.0 Enforce global anti-stacking cooldown immediately when any redeemed pass ends
            val policy = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(app)
            val dayMode = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(app, now)
            val cdMin = if (dayMode.isRedeemBusyRate) policy.redemption.busyGlobalCooldownMin else policy.redemption.idleGlobalCooldownMin
            if (policy.redemption.antiStackingEnabled) {
                YumaoPrefs.setGlobalRedeemCooldownUntilWallMs(app, now + cdMin * 60_000L)
            }
            YumaoPrefs.setWave2ExtensionsUsedForPass(app, 0)
            YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
            YumaoPrefs.clearActiveBreakDeclaration(app)
            RefreezeAlarmReceiver.cancelRefreezeAlarm(app)
            if (prevPassType == ScoutingPulseEngine.PASS_TYPE_SCOUTING) {
                handleScoutingPulseExpiry(app, prevLabel, prevKeyword, now)
            } else {
                WindowOverlayGuard.forceTakeoverOnExpiry(app, prevLabel)
            }
            WindowOverlayGuard.showOrUpdateCapsule(app)
            freezeBlacklist(app, "overdue_refreeze_recovery")
        }
    }

    fun handleScoutingPulseExpiry(
        context: Context,
        prevLabel: String,
        prevKeyword: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val app = context.applicationContext ?: context
        YumaoPrefs.setActivePassType(app, "entertainment")
        YumaoPrefs.setActiveScoutingKeyword(app, "")
        YumaoPrefs.setScoutingNextAllowedWallMs(
            app,
            ScoutingPulseEngine.computeNextCooldownWallMs(nowMs, driftedIntoPlay = false),
        )
        TelemetryBlackbox.recordTrace(app, "scouting", "pulse_expired", prevLabel)
        WindowOverlayGuard.showScoutingReceiptOverlay(app, prevLabel, prevKeyword)
    }

    fun unsuspendTier2AndStudyIfNeeded(context: Context, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val releasePkgs = (YumaoPrefs.lifeUtilityPackages(app) + YumaoPrefs.studyToolPackages(app) + YumaoPrefs.extraSafePackages(app))
            .distinct()
            .filterNot { it in YumaoPrefs.blacklistPackages(app) }
        unsuspendSpecificPackages(app, releasePkgs, "tier2_calibrate", onDone)
    }

    fun unsuspendSpecificPackages(
        context: Context,
        pkgs: Collection<String>,
        reason: String,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val targets = ProtectedAppPolicy.sanitizePackageList(pkgs, 128)
            .filterNot { it == app.packageName || it == ProtectedAppPolicy.SHIZUKU_PACKAGE }
        if (targets.isEmpty()) {
            onDone?.invoke(true, "无需解冻")
            return
        }
        val (ready, code) = isShizukuReady()
        if (!ready) {
            lastStatus = "Shizuku 未在线 ($code)，移出项暂未执行系统解冻"
            onDone?.invoke(false, lastStatus)
            return
        }
        exec.execute {
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, ProtectedAppPolicy.buildUnsuspendShellCmd(targets))
            val ok = out != null && (out.contains("UNSUSPENDED:") || out.contains("NO_TARGETS"))
            lastStatus = if (ok) "已恢复移出黑名单的 ${targets.size} 个软件 ($reason)" else "移出恢复未完成 ($detail)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun unfreezeAllForRecovery(context: Context, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
        YumaoPrefs.clearActiveBreakDeclaration(app)
        RefreezeAlarmReceiver.cancelRefreezeAlarm(app)
        val (ready, code) = isShizukuReady()
        if (!ready) {
            lastStatus = "Shizuku 未在线 ($code)，无法执行系统解冻"
            onDone?.invoke(false, lastStatus)
            return
        }
        exec.execute {
            val installed = listInstalledThirdPartyPackages(app)
            val candidateTargets = ProtectedAppPolicy.sanitizePackageList(
                ProtectedAppPolicy.allUnfreezeTargets(
                    YumaoPrefs.blacklistPackages(app) + YumaoPrefs.controlledUtilityPackages(app),
                    app.packageName,
                ) + installed,
                maxCount = 256,
            ).filterNot { it == app.packageName || it == ProtectedAppPolicy.SHIZUKU_PACKAGE }
            val suspendedTargets = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                candidateTargets.filter { isPackageSystemSuspended(app, it) }
            } else {
                emptyList()
            }
            val targets = if (suspendedTargets.isNotEmpty()) {
                suspendedTargets
            } else {
                ProtectedAppPolicy.sanitizePackageList(
                    YumaoPrefs.blacklistPackages(app) + YumaoPrefs.controlledUtilityPackages(app),
                    maxCount = 64,
                ).filterNot { it == app.packageName || it == ProtectedAppPolicy.SHIZUKU_PACKAGE }
            }
            val (out, detail) = ShizukuProbeClient.runShellCommand(app, ProtectedAppPolicy.buildUnsuspendShellCmd(targets))
            val ok = out != null && (out.contains("UNSUSPENDED:") || out.contains("NO_TARGETS"))
            if (ok) isTempUnfrozen = false
            lastStatus = if (ok) "已恢复全部已冻结软件 (${targets.size} 个 · $reason)" else "恢复未执行 ($detail)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun evaluateCurrentDefensiveLock(context: Context): DefensiveLockDecision {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val sched = YumaoPrefs.schedulePolicy(app)
        val slot = sched.resolveActiveSlot(hour)
        val wartime = YumaoPrefs.isForceStudyOverrideActive(app, now)
        val effectiveTrack = if (wartime) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeSlotTrack.CAMPAIGN_SPRINT else slot.track
        val defPolicy = YumaoPrefs.defensiveLockPolicy(app)
        val (total, am, pm) = ArbiterRuntimeCache.getTodayVerificationTriple(app)
        val tempBreakActive = YumaoPrefs.tempUnfreezeUntilWallMs(app) > now
        val exemptActive = YumaoPrefs.emergencyExemptUntilWallMs(app) > now
        val restDayActive = YumaoPrefs.isSyncedRestDayActiveToday(app, now)
        return DefensiveVerificationEngine.evaluateLockState(
            DefensiveLockContext(
                hourOfDay = hour,
                activeTrack = effectiveTrack,
                policy = defPolicy,
                verifiedTotalToday = total,
                verifiedAmToday = am,
                verifiedPmToday = pm,
                tempBreakOrPassActive = tempBreakActive || restDayActive,
                emergencyExemptActive = exemptActive,
            ),
        )
    }

    fun enforceDefensiveLockIfNeeded(context: Context, reason: String) {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val decision = evaluateCurrentDefensiveLock(app)
        if (!decision.shouldKeepLocked) return
        if (now - YumaoPrefs.lastDefensiveFreezeEnforceWallMs(app) < 90_000L) return
        YumaoPrefs.setLastDefensiveFreezeEnforceWallMs(app, now)
        freezeBlacklist(app, "defensive_$reason")
    }

    fun grantTimedPassForApp(
        context: Context,
        targetPkg: String,
        targetLabel: String,
        minutes: Int,
        passType: String,
        purpose: String,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val nowGrant = System.currentTimeMillis()
        YumaoPrefs.setActivePassType(app, passType)
        YumaoPrefs.setLastTier2AppPassEndMs(app, targetPkg, nowGrant + minutes.coerceIn(1, 45) * 60_000L)
        YumaoPrefs.setWave2ExtensionsUsedForPass(app, 0)
        if (passType == "utility") {
            YumaoPrefs.incrementTodayUtilityPassCount(app)
        }
        YumaoDb.get(app).logDispatchEvent(
            channel = if (passType == "utility") "utility_timed_pass" else "entertainment_pass",
            target = "$targetLabel ${minutes}m",
            outcome = DispatchOutcome.COMPLETED,
            durationSec = minutes * 60,
            verdictText = purpose,
        )
        tempUnfreezeSingleAppForMinutes(
            context = app,
            targetPkg = targetPkg,
            targetLabel = targetLabel,
            minutes = minutes,
            purpose = purpose,
            onDone = onDone,
        )
    }

    fun grantControlledUtilityMicroPass(
        context: Context,
        targetPkg: String,
        targetLabel: String,
        minutes: Int,
        purpose: String,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        grantTimedPassForApp(
            context = context,
            targetPkg = targetPkg,
            targetLabel = targetLabel,
            minutes = minutes,
            passType = "utility",
            purpose = "办事：$purpose",
            onDone = onDone,
        )
    }

    @Volatile private var healedConstitutionalThisSession = false
    @Volatile private var lastFreezeOffHealMs = 0L

    fun healSuspendedAppsWhenFreezeOffAsync(context: Context) {
        val app = context.applicationContext ?: context
        if (YumaoPrefs.shizukuFreezeEnabled(app)) return
        val now = System.currentTimeMillis()
        if (now - lastFreezeOffHealMs < 60_000L) return
        lastFreezeOffHealMs = now
        exec.execute {
            val (ready, _) = isShizukuReady()
            if (!ready) return@execute
            val candidates = ProtectedAppPolicy.sanitizePackageList(
                YumaoPrefs.blacklistPackages(app) +
                    YumaoPrefs.controlledUtilityPackages(app) +
                    ProtectedAppPolicy.DEFAULT_L4_BLACKLIST,
                maxCount = 96,
            ).filterNot { it == app.packageName || it == ProtectedAppPolicy.SHIZUKU_PACKAGE }
            val suspended = candidates.filter { isPackageSystemSuspended(app, it) }
            if (suspended.isNotEmpty()) {
                ShizukuProbeClient.runShellCommand(app, ProtectedAppPolicy.buildUnsuspendShellCmd(suspended))
            }
        }
    }

    /**
     * Startup self-heal via Shizuku: ensures Camera, QR Scanners, Doubao/OEM IMEs, and 2FA authenticators
     * are never left accidentally suspended from earlier versions or manual ADB tests.
     */
    fun healConstitutionalAndImeUnsuspendAsync(context: Context) {
        if (healedConstitutionalThisSession) return
        healedConstitutionalThisSession = true
        val app = context.applicationContext ?: context
        exec.execute {
            val (ready, _) = isShizukuReady()
            if (!ready) return@execute
            val targets = (
                ProtectedAppPolicy.MEDIA_AND_VERIFY_PACKAGES +
                    ProtectedAppPolicy.SYSTEM_UTILITY_PACKAGES +
                    ProtectedAppPolicy.LIFE_AND_NET_PACKAGES
                ).distinct()
            val staticCmd = ProtectedAppPolicy.buildUnsuspendShellCmd(targets)
            val dynamicScanCmd = "PKGS=\$(pm list packages 2>/dev/null | sed 's/^package://' | " +
                "grep -iE '(camera|scan|auth|otp|2fa|qr|vision|lens|github|doubao|\\.ime|input|bitwarden|onepassword|keepass)' | tr '\\n' ' '); " +
                "[ -n \"\$PKGS\" ] && { cmd package unsuspend --user 0 \$PKGS >/dev/null 2>&1 || for p in \$PKGS; do pm unsuspend --user 0 \"\$p\" >/dev/null 2>&1 || true; done; } || true"
            ShizukuProbeClient.runShellCommand(app, "$staticCmd; $dynamicScanCmd")
        }
    }
}
