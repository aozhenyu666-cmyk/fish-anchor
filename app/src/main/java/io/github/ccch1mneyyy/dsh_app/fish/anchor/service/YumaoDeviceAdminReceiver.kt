package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs

class YumaoDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        NextPrefs.setDeviceAdminWarnDisabled(context, false)
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "停用设备管理将降低后台防误删保护，确认要继续吗？"
    }
}
