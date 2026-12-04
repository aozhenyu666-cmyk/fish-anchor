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
        val activePermit = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
            .effectiveActivePermitPkg(AnchorStore.runtime, android.os.SystemClock.elapsedRealtime())
        val targets = PackageFreezePolicy.allFreezeTargets(cfg, app.packageName, activePermit)
        lastTargetCount = targets.size
        if (targets.isEmpty()) {
            lastStatus = "无有效黑名单包名"
            onDone?.invoke(false, lastStatus)
            return
        }
        val cmd = PackageFreezePolicy.buildSuspendShellCmd(targets)
        exec.execute {
            val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
            val ok = out != null && out.contains("SUSPENDED:")
            isFrozen = if (ok) true else isFrozen
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "已冻结 ${targets.size} 个软件 ($reason)" else "冻结未执行 ($status)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun unfreezeAll(context: Context, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val allTargets = PackageFreezePolicy.allUnfreezeTargets(cfg, app.packageName)
        lastTargetCount = allTargets.size
        if (allTargets.isEmpty()) {
            isFrozen = false
            lastStatus = "无解冻目标"
            onDone?.invoke(true, lastStatus)
            return
        }
        val cmd = PackageFreezePolicy.buildUnsuspendShellCmd(allTargets)
        exec.execute {
            val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
            val ok = out != null && out.contains("UNSUSPENDED:")
            if (ok) isFrozen = false
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "已解冻放行 ($reason)" else "解冻未执行 ($status)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun unfreezeSingle(context: Context, pkg: String, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val cmd = PackageFreezePolicy.buildSingleUnsuspendCmd(pkg)
        exec.execute {
            val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
            val ok = out != null && out.contains("UNSUSPENDED_ONE")
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "特批解冻 ${pkg.substringAfterLast('.')} ($reason)" else "单包解冻未执行 ($status)"
            onDone?.invoke(ok, lastStatus)
        }
    }

    fun freezeSingle(context: Context, pkg: String, reason: String, onDone: ((Boolean, String) -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val cmd = PackageFreezePolicy.buildSingleSuspendCmd(pkg)
        exec.execute {
            val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
            val ok = out != null && out.contains("SUSPENDED_ONE")
            lastActionWallMs = System.currentTimeMillis()
            lastStatus = if (ok) "到期复冻 ${pkg.substringAfterLast('.')} ($reason)" else "单包复冻未执行 ($status)"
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
