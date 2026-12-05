package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore

class AnchorDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        if (AnchorStore.config(app).lockEnabled) {
            AnchorKeeperService.ensureRunning(app)
            KeepAliveWatchdog.schedule(app)
        }
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "语锚·静默 正在守护变砖底网与防卸载纪律，停用后将失去防强停与防卸载保护。"
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context, AnchorDeviceAdminReceiver::class.java)

        fun isAdminActive(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            return runCatching { dpm.isAdminActive(componentName(context)) }.getOrDefault(false)
        }

        fun requestActivationIntent(context: Context): Intent =
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "开启设备管理器后，系统将锁定语锚·静默防卸载保护，并在检测到强停篡改时自动锁屏阻断。",
                )
            }

        fun lockScreenNow(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            val admin = componentName(context)
            return runCatching {
                if (dpm.isAdminActive(admin)) {
                    dpm.lockNow()
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }

        fun isDeviceOwner(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            return runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
        }

        fun setSelfUninstallBlocked(context: Context, blocked: Boolean): Boolean {
            if (!isDeviceOwner(context)) return false
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            return runCatching {
                dpm.setUninstallBlocked(componentName(context), context.packageName, blocked)
                true
            }.getOrDefault(false)
        }

        fun setPackagesSuspendedAsOwner(
            context: Context,
            pkgs: List<String>,
            suspended: Boolean,
        ): Pair<Boolean, String> {
            if (!isDeviceOwner(context)) return false to "not_device_owner"
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
                return false to "sdk_below_28"
            }
            if (pkgs.isEmpty()) return true to "empty"
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return false to "dpm_null"
            return runCatching {
                val failed = dpm.setPackagesSuspended(componentName(context), pkgs.toTypedArray(), suspended)
                val okCount = (pkgs.size - failed.size).coerceAtLeast(0)
                true to "dpm_ok:$okCount/${pkgs.size}"
            }.getOrElse { e ->
                false to "dpm_err:${e.javaClass.simpleName}"
            }
        }

        fun adbDeviceOwnerCommand(context: Context): String =
            "adb shell dpm set-device-owner ${context.packageName}/${AnchorDeviceAdminReceiver::class.java.name}"

        fun isDhizukuInstalled(context: Context): Boolean = runCatching {
            context.packageManager.getPackageInfo("com.rosan.dhizuku", 0)
            true
        }.getOrDefault(false)

        fun clearDeviceOwner(context: Context): Pair<Boolean, String> {
            val app = context.applicationContext ?: context
            if (!isDeviceOwner(app)) return true to "not_device_owner"
            val dpm = app.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return false to "dpm_null"
            return runCatching {
                setSelfUninstallBlocked(app, false)
                @Suppress("DEPRECATION")
                dpm.clearDeviceOwnerApp(app.packageName)
                true to "cleared"
            }.getOrElse { e ->
                false to "clear_err:${e.javaClass.simpleName}"
            }
        }
    }
}
