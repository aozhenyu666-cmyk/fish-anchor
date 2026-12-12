package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs

/**
 * Opt-in Device Administrator receiver for anti-uninstall hardening.
 * Can be cleanly deactivated inside an authorized maintenance window
 * (unlocked via 24-char no-paste challenge or delayed 04:00 unlock).
 */
class YumaoDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val app = context.applicationContext ?: context
        if (YumaoPrefs.isMaintenanceWindowActive(app)) {
            return "维护窗已授权开启：允许停用语锚防卸载保护。"
        }
        TelemetryBlackbox.recordEvent(app, "device_admin_disable_blocked")
        return "⚠️ 语锚防卸载保护激活中！请先在主台「防线 Tab」输入 24 位禁粘贴维护码或等待次日 04:00 解锁维护窗。"
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext ?: context, YumaoDeviceAdminReceiver::class.java)

        fun isAdminActive(context: Context): Boolean = runCatching {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            dpm.isAdminActive(componentName(context))
        }.getOrDefault(false)

        fun buildActivateIntent(context: Context): Intent =
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "开启语锚防卸载保护后，系统设置将禁用一键卸载，配合设置页防强停守护阻断冲动毁系统（维护窗可随时安全解除）。",
                )
            }

        fun deactivateInMaintenanceWindow(context: Context): Boolean {
            val app = context.applicationContext ?: context
            if (!YumaoPrefs.isMaintenanceWindowActive(app)) return false
            return runCatching {
                val dpm = app.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
                if (dpm.isAdminActive(componentName(app))) {
                    dpm.removeActiveAdmin(componentName(app))
                }
                true
            }.getOrDefault(false)
        }
    }
}
