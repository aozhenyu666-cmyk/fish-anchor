package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore

/**
 * Immediately freezes newly installed or reinstalled entertainment apps
 * during lock/exam states to close the "uninstall -> reinstall" bypass loophole.
 */
class PackageInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val act = intent?.action ?: return
        if (act != Intent.ACTION_PACKAGE_ADDED && act != Intent.ACTION_PACKAGE_REPLACED) return
        val pkg = intent.data?.schemeSpecificPart?.trim().orEmpty()
        if (pkg.isEmpty()) return

        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val cfg = AnchorStore.config(app)
        val rt = AnchorStore.runtime
        if (PackageFreezePolicy.shouldAutoFreezeNewInstall(pkg, cfg, rt.state, app.packageName)) {
            ShizukuFreezeController.freezeSingle(app, pkg, "new_install_auto_freeze")
            runCatching {
                AnchorStore.db(app).logTelemetry(
                    AnchorStore.todayKey(),
                    "reinstall_frozen",
                    pkg,
                    "自动秒冻新装/重装应用 (${rt.state.label})",
                )
            }
        }
    }
}
