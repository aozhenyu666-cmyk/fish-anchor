package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNotifSignalParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import java.util.UUID

/**
 * Notification listener for:
 * 1) Real Gemini Live status & PendingIntent remote control (Screen Share / Resume / Return);
 * 2) Capturing key incoming notifications directly into SQLite `matter_fragments` (`source='notif'`).
 */
class AnchorLiveNotifListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        refreshFromActive()
    }

    override fun onListenerDisconnected() {
        connected = false
        clearLiveState()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        captureNotificationFragment(sbn)
        refreshFromActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshFromActive()
    }

    private fun captureNotificationFragment(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName?.trim().orEmpty()
        if (pkg !in MONITORED_NOTIF_PACKAGES) return
        val n = sbn.notification ?: return
        if (sbn.isOngoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()).orEmpty().trim()
        if (title.isBlank() && body.isBlank()) return
        val combined = listOf(title, body).filter { it.isNotBlank() }.joinToString("：")
        if (combined.length < 4) return
        val uid = "notif_${pkg}_${sbn.postTime}_${combined.hashCode()}"
        runCatching {
            NextDb.get(applicationContext).insertFragmentIgnoreDup(
                FragmentRow(
                    id = "nf_${UUID.randomUUID().toString().take(8)}",
                    matterId = null, // lands in INBOX until triaged
                    source = "notif",
                    externalUid = uid,
                    summary = combined.take(80),
                    rawContent = "[$pkg] $combined".take(1000),
                    isResolved = false,
                    createdMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun clearLiveState() {
        liveNotificationActive = false
        notifScreenShareActive = false
        notifCameraActive = false
        liveMuted = false
        liveContentIntent = null
        liveScreenShareActionIntent = null
        liveMuteActionIntent = null
        pausedResumeAvailable = false
        pausedResumeActionIntent = null
        pausedContentIntent = null
    }

    private fun refreshFromActive() {
        val list = runCatching { activeNotifications }.getOrNull().orEmpty()
        var foundLive = false
        var foundScreenShare = false
        var foundCamera = false
        var foundMuted = false
        var foundPaused = false
        var contentPi: PendingIntent? = null
        var screenSharePi: PendingIntent? = null
        var mutePi: PendingIntent? = null
        var pausedResumePi: PendingIntent? = null
        var pausedContentPi: PendingIntent? = null

        for (sbn in list) {
            val pkg = sbn.packageName?.trim().orEmpty()
            if (pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) continue
            val n = sbn.notification ?: continue
            val isOngoing = sbn.isOngoing ||
                (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE)) != 0
            val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) n.channelId else null
            val extras = n.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val actions = n.actions.orEmpty()
            val actionTitles = actions.mapNotNull { it.title?.toString() }
            val sig = GeminiNotifSignalParser.parse(
                pkg = pkg,
                channelId = channelId,
                category = n.category,
                isOngoing = isOngoing,
                title = title,
                text = text,
                actionTitles = actionTitles,
                isScreenShareLiveUpdateExtra = extras?.getBoolean(GeminiNotifSignalParser.EXTRA_SCREEN_SHARE_LIVE_UPDATE, false) == true,
                callIsVideoExtra = extras?.getBoolean(GeminiNotifSignalParser.EXTRA_CALL_IS_VIDEO, false) == true,
            )
            if (sig.liveActive) {
                foundLive = true
                foundScreenShare = foundScreenShare || sig.screenShareActive
                foundCamera = foundCamera || sig.cameraActive
                foundMuted = foundMuted || sig.muted
                if (contentPi == null) contentPi = n.contentIntent
                for (act in actions) {
                    val t = act.title?.toString()?.trim()?.lowercase().orEmpty()
                    if (screenSharePi == null && (t.contains("屏幕") || t.contains("screen") || t.contains("share"))) {
                        screenSharePi = act.actionIntent
                    }
                    if (mutePi == null && (t.contains("静音") || t.contains("mute"))) {
                        mutePi = act.actionIntent
                    }
                }
            } else if (sig.pausedResumable) {
                foundPaused = true
                if (pausedContentPi == null) pausedContentPi = n.contentIntent
                for (act in actions) {
                    val t = act.title?.toString()?.trim()?.lowercase().orEmpty()
                    if (pausedResumePi == null && (t.contains("继续") || t.contains("resume") || t.contains("重连"))) {
                        pausedResumePi = act.actionIntent
                    }
                }
            }
        }
        if (foundLive) {
            liveNotificationActive = true
            notifScreenShareActive = foundScreenShare
            notifCameraActive = foundCamera
            liveMuted = foundMuted
            liveContentIntent = contentPi
            liveScreenShareActionIntent = screenSharePi
            liveMuteActionIntent = mutePi
            pausedResumeAvailable = false
            pausedResumeActionIntent = null
            pausedContentIntent = null
        } else {
            clearLiveState()
            if (foundPaused) {
                pausedResumeAvailable = true
                pausedResumeActionIntent = pausedResumePi
                pausedContentIntent = pausedContentPi
            }
        }
    }

    companion object {
        val MONITORED_NOTIF_PACKAGES: Set<String> = setOf(
            "com.tencent.mm",
            "com.tencent.mobileqq",
            "com.google.android.gm",
            "com.hpbr.bosszhipin",
            "com.android.mms",
            "com.vivo.mms",
        )

        @Volatile var connected: Boolean = false
            private set
        @Volatile var liveNotificationActive: Boolean = false
            private set
        @Volatile var notifScreenShareActive: Boolean = false
            private set
        @Volatile var notifCameraActive: Boolean = false
            private set
        @Volatile var liveMuted: Boolean = false
            private set
        @Volatile var pausedResumeAvailable: Boolean = false
            private set
        @Volatile private var liveContentIntent: PendingIntent? = null
        @Volatile private var liveScreenShareActionIntent: PendingIntent? = null
        @Volatile private var liveMuteActionIntent: PendingIntent? = null
        @Volatile private var pausedResumeActionIntent: PendingIntent? = null
        @Volatile private var pausedContentIntent: PendingIntent? = null

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val cn = ComponentName(context, AnchorLiveNotifListener::class.java).flattenToString()
            return flat.contains(cn)
        }

        fun triggerNotificationScreenShare(): Boolean =
            liveScreenShareActionIntent?.let { runCatching { it.send(); true }.getOrDefault(false) } ?: false

        fun triggerReturnToActiveLive(): Boolean =
            liveContentIntent?.let { runCatching { it.send(); true }.getOrDefault(false) } ?: false

        fun triggerPausedResume(): Boolean =
            pausedResumeActionIntent?.let { runCatching { it.send(); true }.getOrDefault(false) }
                ?: pausedContentIntent?.let { runCatching { it.send(); true }.getOrDefault(false) }
                ?: false
    }
}
