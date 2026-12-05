package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ComponentName
import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import java.util.concurrent.Executors

/**
 * Executes OS-level `pm suspend` / `pm unsuspend` and AccessibilityService self-healing via Shizuku.
 */
object ShizukuFreezeController {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "AnchorFreezeWorker").apply { isDaemon = true }
    }

    @Volatile var isFrozen: Boolean = false
        private set
    @Volatile var lastStatus: String = "未触发"
        private set
    @Volatile var lastActionWallMs: Long = 0L
        private set
    @Volatile var lastTargetCount: Int = 0
        private set

    fun freezeAll(context: Context, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        if (!cfg.lockEnabled || !cfg.shizukuFreezeEnabled) {
            lastStatus = "冻结开关已关闭"
            onDone?.invoke(false, lastStatus)
            return
        }
        val rt = AnchorStore.runtime
        val activePermit = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
            .effectiveActivePermitPkg(rt, android.os.SystemClock.elapsedRealtime())
        val targets = if (cfg.whitelistOnlyFreezeMode) {
            val installed = DeviceAuthorityController.listInstalledThirdPartyPackages(app)
            PackageFreezePolicy.resolveWhitelistOnlyTargets(
                installedThirdPartyPkgs = installed,
                config = cfg,
                ownPackage = app.packageName,
                activePermitPkg = activePermit,
                extraExamAllowed = rt.examAllowedPkgs,
            )
        } else {
            PackageFreezePolicy.allFreezeTargets(cfg, app.packageName, activePermit)
                .filterNot { it in rt.examAllowedPkgs }
        }
        lastTargetCount = targets.size
        if (targets.isEmpty()) {
            lastStatus = "无有效冻结目标"
            onDone?.invoke(false, lastStatus)
            return
        }
        exec.execute {
            DeviceAuthorityController.syncUninstallProtection(app)
            val (ok, detail) = DeviceAuthorityController.suspendTargets(app, targets)
            isFrozen = if (ok) true else isFrozen
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "已冻结 ${targets.size} 个软件 ($reason)" else "冻结未执行 ($detail)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun unfreezeAll(
        context: Context,
        reason: String,
        onDone: ((Boolean, String) -> Unit)? = null,
        includeInstalled: Boolean = false,
    ) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val baseTargets = PackageFreezePolicy.allUnfreezeTargets(cfg, app.packageName)
        val tracked = DeviceAuthorityController.getRecordedFrozenTargets(app)
        val installed = if (includeInstalled) {
            DeviceAuthorityController.listInstalledThirdPartyPackages(app)
        } else {
            emptyList()
        }
        val allTargets = PackageFreezePolicy.sanitizePackageList(baseTargets + tracked + installed, app.packageName, 256)
        lastTargetCount = allTargets.size
        if (allTargets.isEmpty()) {
            isFrozen = false
            lastStatus = "无解冻目标"
            onDone?.invoke(true, lastStatus)
            return
        }
        exec.execute {
            DeviceAuthorityController.syncUninstallProtection(app)
            val (ok, detail) = DeviceAuthorityController.unsuspendTargets(app, allTargets)
            if (ok) {
                isFrozen = false
                DeviceAuthorityController.clearRecordedFrozenTargets(app)
            }
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "已解冻放行 ($reason)" else "解冻未执行 ($detail)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    /**
     * One-tap reversible reset: exits any active lock/exam/brick state back to IDLE_STANDBY,
     * logs the unlock audit event, and runs unfreezeAll across known + installed targets.
     */
    fun emergencyUnfreezeEverything(
        context: Context,
        reason: String = "manual_emergency_unfreeze",
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        AnchorStore.updateRuntime(app) { rt ->
            rt.copy(
                state = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState.IDLE_STANDBY,
                stateEndsElapsedMs = 0L,
                activePermitPkg = "",
                examTitle = "",
                examAllowedPkgs = emptyList(),
                examCheckpoints = emptyList(),
                nextExamHeartbeatElapsedMs = 0L,
                pendingWakeProofTitle = "",
                wakeProofAttempts = 0,
                wakeProofRepromptElapsedMs = 0L,
            )
        }
        runCatching {
            AnchorStore.db(app).appendBrainMessage(
                day = AnchorStore.todayKey(),
                role = "assistant",
                content = "一键全部解冻恢复 ($reason)：已回到待命态并恢复软件可用。",
                badges = listOf("🔓 全部解冻"),
            )
        }
        unfreezeAll(app, reason, onDone, includeInstalled = true)
    }

    fun unfreezeSingle(context: Context, pkg: String, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        exec.execute {
            val (ok, detail) = if (AnchorDeviceAdminReceiver.isDeviceOwner(app)) {
                AnchorDeviceAdminReceiver.setPackagesSuspendedAsOwner(app, listOf(pkg), false)
            } else {
                val cmd = PackageFreezePolicy.buildSingleUnsuspendCmd(pkg)
                val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
                (out != null && out.contains("UNSUSPENDED_ONE")) to status
            }
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "特批解冻 ${pkg.substringAfterLast('.')} ($reason)" else "单包解冻未执行 ($detail)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun freezeSingle(context: Context, pkg: String, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        exec.execute {
            DeviceAuthorityController.recordFrozenTargets(app, listOf(pkg))
            val (ok, detail) = if (AnchorDeviceAdminReceiver.isDeviceOwner(app)) {
                AnchorDeviceAdminReceiver.setPackagesSuspendedAsOwner(app, listOf(pkg), true)
            } else {
                val cmd = PackageFreezePolicy.buildSingleSuspendCmd(pkg)
                val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
                (out != null && out.contains("SUSPENDED_ONE")) to status
            }
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "到期复冻 ${pkg.substringAfterLast('.')} ($reason)" else "单包复冻未执行 ($detail)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun healAccessibility(context: Context, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val cn = ComponentName(app.packageName, AnchorA11yService::class.java.name).flattenToString()
        val script = """
            cur=${'$'}(settings get secure enabled_accessibility_services 2>/dev/null)
            case ":${'$'}cur:" in
              *:"$cn":*) ;;
              *)
                if [ -z "${'$'}cur" ] || [ "${'$'}cur" = "null" ]; then
                  settings put secure enabled_accessibility_services "$cn"
                else
                  settings put secure enabled_accessibility_services "${'$'}cur:$cn"
                fi
                ;;
            esac
            settings put secure accessibility_enabled 1
            echo "HEALED_A11Y"
        """.trimIndent()
        exec.execute {
            val (out, status) = ShizukuProbeClient.runShellCommand(app, script)
            val ok = out != null && out.contains("HEALED_A11Y")
            lastStatus = if (ok) "无障碍服务已通过 Shizuku 自愈激活" else "无障碍自愈失败 ($status)"
            onDone?.invoke(ok, lastStatus)
        }
    }
}
