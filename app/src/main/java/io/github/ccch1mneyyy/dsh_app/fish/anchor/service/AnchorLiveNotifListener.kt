package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNotifSignalParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy

/**
 * NotificationListenerService powering:
 * 1) Ongoing Gemini / Google Voice Live notifications (`convmode_notification_channel_id` + hidden extras);
 * 2) Direct PendingIntent remote control for Screen Share ("屏幕") & returning to active Live;
 * 3) Zero-extra-permission `MediaSessionManager.getActiveSessions` query for Option A audio mutual exclusion.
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
        activeMediaPkg = ""
        activeMediaTitle = ""
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        captureMonitoredIntelNotification(sbn)
        refreshFromActive()
    }

    private fun captureMonitoredIntelNotification(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName?.trim().orEmpty()
        if (pkg !in io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.MONITORED_PACKAGES) {
            return
        }
        val n = sbn.notification ?: return
        if (sbn.isOngoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val app = applicationContext ?: this
        val vips = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs.intelVipKeywords(app)
        val item = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.classifyNotification(
            pkg = pkg,
            rawTitle = title,
            rawText = body,
            nowWallMs = System.currentTimeMillis(),
            customVipKeywords = vips,
        ) ?: return
        synchronized(inboxLock) {
            val cur = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.decodeList(
                io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs.aggregatedNotifInboxJson(app),
            )
            val merged = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.mergeIncoming(cur, item)
            io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs.setAggregatedNotifInboxJson(
                app,
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine.encodeList(merged),
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshFromActive()
    }

    private fun clearLiveState() {
        liveNotificationActive = false
        notifScreenShareActive = false
        notifCameraActive = false
        liveMuted = false
        liveContentIntent = null
        liveScreenShareActionIntent = null
        liveMuteActionIntent = null
    }

    private fun clearPausedState() {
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
        val rawSnapshot = ArrayList<String>()

        for (sbn in list) {
            val pkg = sbn.packageName?.trim().orEmpty()
            if (pkg !in ProtectedAppPolicy.GEMINI_PACKAGES) {
                continue
            }
            val n = sbn.notification ?: continue
            val isOngoing = sbn.isOngoing ||
                (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE)) != 0
            val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) n.channelId else null
            val extras = n.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val actions = n.actions.orEmpty()
            val actionTitles = actions.mapNotNull { it.title?.toString() }
            val isScreenShareExtra = extras?.getBoolean(GeminiNotifSignalParser.EXTRA_SCREEN_SHARE_LIVE_UPDATE, false) == true
            val isVideoExtra = extras?.getBoolean(GeminiNotifSignalParser.EXTRA_CALL_IS_VIDEO, false) == true

            val sig = GeminiNotifSignalParser.parse(
                pkg = pkg,
                channelId = channelId,
                category = n.category,
                isOngoing = isOngoing,
                title = title,
                text = text,
                actionTitles = actionTitles,
                isScreenShareLiveUpdateExtra = isScreenShareExtra,
                callIsVideoExtra = isVideoExtra,
            )
            rawSnapshot.add(
                "$pkg | ch=${channelId.orEmpty()} | ongoing=$isOngoing | title=${title.orEmpty().take(28)} | text=${text.orEmpty().take(36)} | acts=${actionTitles.joinToString("/")} | parsedLive=${sig.liveActive}",
            )
            if (sig.liveActive) {
                foundLive = true
                foundScreenShare = foundScreenShare || sig.screenShareActive
                foundCamera = foundCamera || sig.cameraActive
                foundMuted = foundMuted || sig.muted
                if (contentPi == null) contentPi = n.contentIntent
                for (act in actions) {
                    val actTitle = act.title?.toString()?.trim()?.lowercase().orEmpty()
                    if (actTitle.isEmpty()) continue
                    if (screenSharePi == null && (actTitle.contains("屏幕") || actTitle.contains("screen") || actTitle.contains("share"))) {
                        screenSharePi = act.actionIntent
                    }
                    if (mutePi == null && (actTitle.contains("静音") || actTitle.contains("mute"))) {
                        mutePi = act.actionIntent
                    }
                }
            } else if (sig.pausedResumable) {
                foundPaused = true
                if (pausedContentPi == null) pausedContentPi = n.contentIntent
                for (act in actions) {
                    val actTitle = act.title?.toString()?.trim()?.lowercase().orEmpty()
                    if (actTitle.isEmpty()) continue
                    if (pausedResumePi == null && (
                            actTitle.contains("继续") ||
                                actTitle.contains("resume") ||
                                actTitle.contains("重连") ||
                                actTitle.contains("reconnect")
                            )
                    ) {
                        pausedResumePi = act.actionIntent
                    }
                }
            }
        }

        lastGeminiNotifRawDetails = rawSnapshot
        if (foundLive) {
            liveNotificationActive = true
            notifScreenShareActive = foundScreenShare
            notifCameraActive = foundCamera
            liveMuted = foundMuted
            liveContentIntent = contentPi
            liveScreenShareActionIntent = screenSharePi
            liveMuteActionIntent = mutePi
            clearPausedState()
        } else {
            clearLiveState()
            if (foundPaused) {
                pausedResumeAvailable = true
                pausedResumeActionIntent = pausedResumePi
                pausedContentIntent = pausedContentPi
            } else {
                clearPausedState()
            }
        }

        val media = queryActivePlayingMedia(this)
        activeMediaPkg = media?.first.orEmpty()
        activeMediaTitle = media?.second.orEmpty()
    }

    companion object {
        private val inboxLock = Any()
        @Volatile var connected: Boolean = false
            private set
        @Volatile var liveNotificationActive: Boolean = false
            private set
        @Volatile var notifScreenShareActive: Boolean = false
            private set
        @Volatile var notifCameraActive: Boolean = false
            private set
        @Volatile var liveContentIntent: PendingIntent? = null
            private set
        @Volatile var liveScreenShareActionIntent: PendingIntent? = null
            private set
        @Volatile var liveMuteActionIntent: PendingIntent? = null
            private set
        @Volatile var liveMuted: Boolean = false
            private set
        @Volatile var pausedResumeAvailable: Boolean = false
            private set
        @Volatile var pausedResumeActionIntent: PendingIntent? = null
            private set
        @Volatile var pausedContentIntent: PendingIntent? = null
            private set
        @Volatile var activeMediaPkg: String = ""
            private set
        @Volatile var activeMediaTitle: String = ""
            private set
        @Volatile var lastGeminiNotifRawDetails: List<String> = emptyList()
            private set

        fun hasScreenShareAction(): Boolean = liveScreenShareActionIntent != null

        fun triggerNotificationScreenShare(): Boolean {
            val pi = liveScreenShareActionIntent ?: return false
            return runCatching {
                pi.send()
                true
            }.getOrDefault(false)
        }

        fun triggerReturnToActiveLive(): Boolean {
            val pi = liveContentIntent ?: return false
            return runCatching {
                pi.send()
                true
            }.getOrDefault(false)
        }

        fun triggerPausedResume(): Boolean {
            val resumePi = pausedResumeActionIntent
            if (resumePi != null && runCatching { resumePi.send(); true }.getOrDefault(false)) {
                return true
            }
            val contentPi = pausedContentIntent ?: return false
            return runCatching {
                contentPi.send()
                true
            }.getOrDefault(false)
        }

        fun triggerUnmuteIfMuted(): Boolean {
            if (!liveMuted) return false
            val pi = liveMuteActionIntent ?: return false
            return runCatching {
                pi.send()
                true
            }.getOrDefault(false)
        }

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val cn = ComponentName(context, AnchorLiveNotifListener::class.java).flattenToString()
            return flat.contains(cn)
        }

        fun queryActivePlayingMedia(context: Context): Pair<String, String>? {
            if (!isPermissionGranted(context)) return null
            return runCatching {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
                val cn = ComponentName(context, AnchorLiveNotifListener::class.java)
                val sessions = msm.getActiveSessions(cn)
                for (ctrl in sessions) {
                    val pkg = ctrl.packageName?.trim().orEmpty()
                    if (pkg.isEmpty() || pkg in ProtectedAppPolicy.GEMINI_PACKAGES || pkg == context.packageName) continue
                    val st = ctrl.playbackState?.state ?: continue
                    if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) {
                        val title = ctrl.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
                        return pkg to title
                    }
                }
                null
            }.getOrNull()
        }
    }
}
