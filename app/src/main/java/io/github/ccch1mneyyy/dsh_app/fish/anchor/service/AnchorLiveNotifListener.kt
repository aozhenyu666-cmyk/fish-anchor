package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiNotifSignalParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Notification listener v27.1:
 * - Tracks real Gemini Live status & PendingIntent remote controls.
 * - Snoozes non-urgent/entertainment notifications during active RUNNING slices,
 *   flushing summaries straight into CHORE pool when the slice finishes.
 */
class AnchorLiveNotifListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        refreshFromActive()
        ensureGuardianMeshAlive("notif_connected")
    }

    override fun onListenerDisconnected() {
        connected = false
        clearLiveState()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        handleIncomingOrSnooze(sbn)
        refreshFromActive()
        ensureGuardianMeshAlive("notif_posted")
    }

    private fun ensureGuardianMeshAlive(tag: String) {
        val now = System.currentTimeMillis()
        if (now - lastHostReviveMs < 60_000L) return
        val app = applicationContext
        if (!AnchorGuardianService.isAliveRecent(app, now) || AnchorA11yService.instance == null) {
            lastHostReviveMs = now
            ServiceRevivalCoordinator.reviveAllBackgroundMonitors(app, tag)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshFromActive()
    }

    private fun handleIncomingOrSnooze(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName?.trim().orEmpty()
        if (pkg == packageName || pkg in ProtectedAppPolicy.GEMINI_PACKAGES || pkg in ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES) return
        val n = sbn.notification ?: return
        if (sbn.isOngoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()).orEmpty().trim()
        val combined = listOf(title, body).filter { it.isNotBlank() }.joinToString("：")

        // Auto-capture real job-hunting / interview notifications (+5 pts, capped +15/hour)
        val jobHit = matchJobAutoCapture(pkg, title, body)
        if (jobHit != null) {
            val now = System.currentTimeMillis()
            val db = runCatching { NextDb.get(applicationContext) }.getOrNull()
            val topMain = db?.listMatters(lane = "MAINLINE")?.firstOrNull()
            val uid = buildAutoCaptureUid(pkg, NextDb.todayKey(now), jobHit.summary)
            val inserted = db?.insertFragmentIgnoreDup(
                FragmentRow(
                    id = "ac_${UUID.randomUUID().toString().take(8)}",
                    matterId = topMain?.id, source = "auto_capture", externalUid = uid,
                    summary = "[AUTO_CAPTURE] ${jobHit.summary}".take(80),
                    rawContent = "DURATION_MIN:5\n[$pkg] ${jobHit.summary}", isResolved = true, createdMs = now,
                ),
            ) == true
            if (inserted) {
                val hk = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine.hourBucketKey(now)
                val usedPts = NextPrefs.autoCaptureHourlyPts(applicationContext, hk)
                val grant = (15 - usedPts).coerceIn(0, 5)
                if (grant > 0) {
                    NextPrefs.addAutoCaptureHourlyPts(applicationContext, hk, grant)
                    NextPrefs.addBreakBankMin(applicationContext, grant)
                }
                NextPrefs.setLastProductiveWorkMs(applicationContext, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(applicationContext, now))
                if (jobHit.isInterviewOrTest && topMain != null) {
                    db.insertFragmentIgnoreDup(
                        FragmentRow("iv_${UUID.randomUUID().toString().take(8)}", topMain.id, "user_note", summary = "待排班 · 面试前模拟追问：${jobHit.summary}".take(100), rawContent = jobHit.summary, createdMs = now),
                    )
                }
                Thread { runCatching { ObsidianSafSyncService.writeToInbox(applicationContext, "自动抓账_${NextDb.todayKey(now)}", "求职自动记账", listOf("auto-capture"), "事件：${jobHit.summary}\n奖励：+${grant}m", topMain?.id) } }.start()
            }
            return
        }

        // Snooze non-urgent / blacklisted notifications during active RUNNING slice
        val slot = runCatching { NextDb.get(applicationContext).getActiveSlot() }.getOrNull()
        val isEnt = pkg in NextPrefs.blacklistPackages(applicationContext) || pkg in NextPrefs.bufferHybridPackages(applicationContext)
        if (slot != null && slot.status == "RUNNING" && (isEnt || pkg in MONITORED_NOTIF_PACKAGES)) {
            val remainMs = (slot.endsMs - System.currentTimeMillis()).coerceIn(60_000L, 25 * 60_000L)
            runCatching { snoozeNotification(sbn.key, remainMs) }
            if (combined.length >= 4) snoozedQueue.add("[延后通知] $combined".take(60))
            return
        }

        if (pkg in MONITORED_NOTIF_PACKAGES && combined.length >= 4) {
            val uid = "notif_${pkg}_${sbn.postTime}_${combined.hashCode()}"
            runCatching {
                NextDb.get(applicationContext).insertFragmentIgnoreDup(
                    FragmentRow(
                        id = "nf_${UUID.randomUUID().toString().take(8)}",
                        matterId = null, source = "notif", externalUid = uid,
                        summary = combined.take(80),
                        rawContent = "[$pkg] $combined".take(1000),
                        syncState = "PENDING_AI",
                        createdMs = System.currentTimeMillis(),
                    ),
                )
            }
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
            val isOngoing = sbn.isOngoing || (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE)) != 0
            val extras = n.extras
            val actions = n.actions.orEmpty()
            val sig = GeminiNotifSignalParser.parse(
                pkg = pkg, channelId = n.channelId, category = n.category, isOngoing = isOngoing,
                title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                actionTitles = actions.mapNotNull { it.title?.toString() },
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
                    if (screenSharePi == null && (t.contains("屏幕") || t.contains("screen") || t.contains("share"))) screenSharePi = act.actionIntent
                    if (mutePi == null && (t.contains("静音") || t.contains("mute"))) mutePi = act.actionIntent
                }
            } else if (sig.pausedResumable) {
                foundPaused = true
                if (pausedContentPi == null) pausedContentPi = n.contentIntent
                for (act in actions) {
                    val t = act.title?.toString()?.trim()?.lowercase().orEmpty()
                    if (pausedResumePi == null && (t.contains("继续") || t.contains("resume") || t.contains("重连"))) pausedResumePi = act.actionIntent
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
        val JOB_CAPTURE_PACKAGES: Set<String> = setOf(
            "com.hpbr.bosszhipin", "com.lietou.mishu", "com.zhaopin.social", "com.nowcoder.app.florida",
            "com.tencent.androidqqmail", "com.netease.mail", "com.microsoft.office.outlook", "com.google.android.gm", "com.tencent.mm",
        )
        private val JOB_CAPTURE_RE = Regex("(投递成功|已投递|面试邀约|邀请您面试|预约面试|笔试通知|笔试邀请|HR.*回复|新消息.*招聘|简历被查看|通过初筛)", RegexOption.IGNORE_CASE)
        private val INTERVIEW_TEST_RE = Regex("(面试邀约|预约面试|笔试)")

        data class JobCaptureMatch(val summary: String, val isInterviewOrTest: Boolean)

        fun matchJobAutoCapture(pkg: String, title: String, body: String): JobCaptureMatch? {
            if (pkg.trim() !in JOB_CAPTURE_PACKAGES) return null
            val combined = listOf(title.trim(), body.trim()).filter { it.isNotBlank() }.joinToString("：")
            if (combined.length < 4 || !JOB_CAPTURE_RE.containsMatchIn(combined)) return null
            return JobCaptureMatch(combined.replace(Regex("\\s+"), " ").take(48), INTERVIEW_TEST_RE.containsMatchIn(combined))
        }

        val MONITORED_NOTIF_PACKAGES: Set<String> = setOf(
            "com.tencent.mm",
            "com.tencent.mobileqq",
            "com.google.android.gm",
            "com.hpbr.bosszhipin",
            "com.android.mms",
            "com.vivo.mms",
        )
        private val snoozedQueue = CopyOnWriteArrayList<String>()

        @Volatile var connected = false
            private set
        @Volatile var liveNotificationActive = false
            private set
        @Volatile var notifScreenShareActive = false
            private set
        @Volatile var notifCameraActive = false
            private set
        @Volatile var liveMuted = false
            private set
        @Volatile var pausedResumeAvailable = false
            private set
        @Volatile private var liveContentIntent: PendingIntent? = null
        @Volatile private var liveScreenShareActionIntent: PendingIntent? = null
        @Volatile private var liveMuteActionIntent: PendingIntent? = null
        @Volatile private var pausedResumeActionIntent: PendingIntent? = null
        @Volatile private var pausedContentIntent: PendingIntent? = null
        @Volatile private var lastHostReviveMs: Long = 0L

        internal fun buildAutoCaptureUid(pkg: String, dayKey: String, summary: String): String {
            val norm = summary.trim().replace(Regex("\\s+"), " ")
            return "ac_${pkg}_${dayKey}_${norm.hashCode()}"
        }

        fun flushSnoozedIntoChores(context: Context): Int {
            if (snoozedQueue.isEmpty()) return 0
            val copy = snoozedQueue.toList()
            snoozedQueue.clear()
            val db = NextDb.get(context)
            val now = System.currentTimeMillis()
            copy.distinct().take(10).forEach { msg ->
                runCatching {
                    db.upsertMatter(
                        MatterRow(
                            id = "c_${UUID.randomUUID().toString().take(8)}",
                            lane = "CHORE", category = "LIFE",
                            title = msg.take(26),
                            stage = "切片延后", nextStep = msg, lastTouchedMs = now, createdMs = now, updatedMs = now,
                        ),
                    )
                }
            }
            return copy.size
        }

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            return flat.contains(ComponentName(context, AnchorLiveNotifListener::class.java).flattenToString())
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
