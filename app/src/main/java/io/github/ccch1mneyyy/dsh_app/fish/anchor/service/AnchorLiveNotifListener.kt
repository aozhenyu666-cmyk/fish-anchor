package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy

/**
 * Lightweight NotificationListenerService that strengthens Gemini Live detection
 * by checking ongoing voice/Live notifications from Gemini or Google QuickSearchBox.
 */
class AnchorLiveNotifListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        refreshFromActive()
    }

    override fun onListenerDisconnected() {
        connected = false
        liveNotificationActive = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshFromActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshFromActive()
    }

    private fun refreshFromActive() {
        val list = runCatching { activeNotifications }.getOrNull().orEmpty()
        var found = false
        for (sbn in list) {
            val pkg = sbn.packageName ?: continue
            if (pkg != ProtectedAppPolicy.GEMINI_PACKAGE && pkg != ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE) {
                continue
            }
            val n = sbn.notification ?: continue
            val isOngoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
            val title = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = n.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val joined = "$title $text".lowercase()
            if (isOngoing && (joined.contains("live") || joined.contains("通话") || joined.contains("语音") || joined.contains("正在"))) {
                found = true
                break
            }
        }
        liveNotificationActive = found
    }

    companion object {
        @Volatile var connected: Boolean = false
            private set
        @Volatile var liveNotificationActive: Boolean = false
            private set

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val cn = ComponentName(context, AnchorLiveNotifListener::class.java).flattenToString()
            return flat.contains(cn)
        }
    }
}
