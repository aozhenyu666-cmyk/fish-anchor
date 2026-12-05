package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.pm.ApplicationInfo
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MaintenanceWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore

/**
 * Unified 3-tier system privilege executor:
 * Device Owner -> Shizuku shell -> Accessibility guard.
 * Handles whitelist-only installed app enumeration and maintenance-window-aware anti-uninstall locking.
 */
object DeviceAuthorityController {
    private const val PREFS_NAME = "fish_anchor_authority"
    private const val KEY_TRACKED_FROZEN = "tracked_frozen_pkgs"

    fun listInstalledThirdPartyPackages(context: Context): List<String> = runCatching {
        val pm = context.packageManager
        pm.getInstalledApplications(0)
            .asSequence()
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .map { it.packageName }
            .distinct()
            .toList()
    }.getOrDefault(emptyList())

    fun recordFrozenTargets(context: Context, targets: Collection<String>) {
        if (targets.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val merged = (prefs.getStringSet(KEY_TRACKED_FROZEN, emptySet()) ?: emptySet()) + targets
        prefs.edit().putStringSet(KEY_TRACKED_FROZEN, merged).apply()
    }

    fun getRecordedFrozenTargets(context: Context): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_TRACKED_FROZEN, emptySet()) ?: emptySet()

    fun clearRecordedFrozenTargets(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_TRACKED_FROZEN).apply()
    }

    fun suspendTargets(context: Context, targets: List<String>): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        if (targets.isEmpty()) return false to "no_targets"
        recordFrozenTargets(app, targets)
        if (AnchorDeviceAdminReceiver.isDeviceOwner(app)) {
            val (ok, msg) = AnchorDeviceAdminReceiver.setPackagesSuspendedAsOwner(app, targets, true)
            if (ok) return true to msg
        }
        val cmd = PackageFreezePolicy.buildSuspendShellCmd(targets)
        val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
        val ok = out != null && out.contains("SUSPENDED:")
        return ok to if (ok) "shizuku_suspended:${targets.size}" else status
    }

    fun unsuspendTargets(context: Context, targets: List<String>): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        if (targets.isEmpty()) return true to "empty"
        if (AnchorDeviceAdminReceiver.isDeviceOwner(app)) {
            val (ok, msg) = AnchorDeviceAdminReceiver.setPackagesSuspendedAsOwner(app, targets, false)
            if (ok) return true to msg
        }
        val cmd = PackageFreezePolicy.buildUnsuspendShellCmd(targets)
        val (out, status) = ShizukuProbeClient.runShellCommand(app, cmd)
        val ok = out != null && out.contains("UNSUSPENDED:")
        return ok to if (ok) "shizuku_unsuspended:${targets.size}" else status
    }

    fun syncUninstallProtection(context: Context) {
        val app = context.applicationContext ?: context
        if (!AnchorDeviceAdminReceiver.isDeviceOwner(app)) return
        val cfg = AnchorStore.config(app)
        val minOfDay = AnchorStore.minuteOfDay()
        val shouldLock = cfg.lockEnabled &&
            cfg.deviceOwnerUninstallBlock &&
            !MaintenanceWindowPolicy.canEditProtectedSettings(minOfDay, cfg)
        AnchorDeviceAdminReceiver.setSelfUninstallBlocked(app, shouldLock)
    }

    fun authorityBadge(context: Context): String = when {
        AnchorDeviceAdminReceiver.isDeviceOwner(context) -> "Device Owner"
        LiveSignalEngine.isShizukuPermissionGranted() -> "Shizuku"
        AnchorDeviceAdminReceiver.isDhizukuInstalled(context) -> "Dhizuku 待授"
        else -> "无障碍"
    }
}
