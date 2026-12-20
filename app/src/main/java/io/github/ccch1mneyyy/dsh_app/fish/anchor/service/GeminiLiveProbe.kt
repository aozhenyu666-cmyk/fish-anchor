package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerPacketEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import java.util.concurrent.Executors

data class GeminiLiveReport(
    val bardInstalled: Boolean,
    val liveHostInstalled: Boolean,
    val a11yEnabled: Boolean,
    val notifGranted: Boolean,
    val liveOnline: Boolean,
    val ghostSuspected: Boolean,
    val audioInComm: Boolean,
    val virtualDisplayActive: Boolean,
    val todayLiveMin: Int,
    val todayTextMin: Int,
    val summary: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "bardInstalled" to bardInstalled,
        "liveHostInstalled" to liveHostInstalled,
        "a11yEnabled" to a11yEnabled,
        "notifGranted" to notifGranted,
        "liveOnline" to liveOnline,
        "ghostSuspected" to ghostSuspected,
        "audioInComm" to audioInComm,
        "virtualDisplayActive" to virtualDisplayActive,
        "todayLiveMin" to todayLiveMin,
        "todayTextMin" to todayTextMin,
        "summary" to summary,
    )
}

/** Distilled Gemini Live hardware & install diagnostic probe. */
object GeminiLiveProbe {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "GeminiLiveProbe").apply { isDaemon = true }
    }

    fun collectSnapshotSync(context: Context): GeminiLiveReport {
        val app = context.applicationContext ?: context
        val pm = app.packageManager
        val bardOk = runCatching { pm.getPackageInfo(ProtectedAppPolicy.GEMINI_PACKAGE, 0); true }.getOrDefault(false)
        val hostOk = runCatching { pm.getPackageInfo(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, 0); true }.getOrDefault(false)
        val a11yOk = runCatching { AnchorA11yService.isEnabledInSettings(app) }.getOrDefault(false)
        val notifOk = runCatching { AnchorLiveNotifListener.isPermissionGranted(app) }.getOrDefault(false)
        val hw = runCatching { LiveHardwareSensor.sample(app) }.getOrDefault(LiveHardwareSensor.lastSnapshot)
        val day = NextDb.todayKey()
        val liveMin = NextPrefs.todayLiveSec(app, day) / 60
        val textMin = NextPrefs.todayGeminiTextSec(app, day) / 60
        val summary = when {
            !bardOk && !hostOk -> "未检测到 Gemini 或 Google Live 宿主"
            hw.ghostNotifSuspected -> "检测到幽灵残留通知（硬件未在通话/投屏）"
            hw.liveOnline -> "Live 硬件真值在线（今日 Live ${liveMin}m / 文字 ${textMin}m）"
            !a11yOk -> "无障碍未开，无法自动填简报与抓回执"
            else -> "就绪待命（今日 Live ${liveMin}m / 文字 ${textMin}m）"
        }
        return GeminiLiveReport(
            bardInstalled = bardOk,
            liveHostInstalled = hostOk,
            a11yEnabled = a11yOk,
            notifGranted = notifOk,
            liveOnline = hw.liveOnline,
            ghostSuspected = hw.ghostNotifSuspected,
            audioInComm = hw.liveOnline || hw.inPhoneCall,
            virtualDisplayActive = hw.screenShareOnline,
            todayLiveMin = liveMin,
            todayTextMin = textMin,
            summary = summary,
        )
    }

    fun probeAsync(context: Context, onDone: (GeminiLiveReport) -> Unit) {
        val app = context.applicationContext ?: context
        exec.execute { onDone(collectSnapshotSync(app)) }
    }

    fun launchGeminiApp(
        context: Context,
        copyBriefFirst: Boolean = true,
        scenario: GeminiTriggerScenario = GeminiTriggerScenario.FIXED_PLAN_IGNITE,
        extraDraft: String = "",
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        if (copyBriefFirst) {
            val db = NextDb.get(app)
            val slot = db.getActiveSlot()
            val matter = slot.matterId?.let { db.getMatter(it) } ?: db.listMatters(lane = "MAINLINE").firstOrNull()
            val brief = GeminiTriggerPacketEngine.buildPacket(
                scenario,
                GeminiTriggerContext(
                    dayKey = NextDb.todayKey(),
                    mainlineTitle = matter?.title ?: "找工作",
                    nextStepBookmark = matter?.nextStep.orEmpty(),
                    durationMin = slot.durationMin,
                    dueFsrsHint = db.listDueFsrsFragments(System.currentTimeMillis(), 1).firstOrNull()?.summary.orEmpty(),
                    livingMemorySnippet = ObsidianSafSyncService.buildCurrentLivingMemory(app),
                    noteSnippet = ObsidianSafSyncService.findRelatedNotes(app, matter?.title.orEmpty(), 1).firstOrNull()?.summarySnippet.orEmpty(),
                    todayStudyMin = UsageStatsCollector.collectToday(app).studyMin,
                    todayEntMin = UsageStatsCollector.collectToday(app).entertainmentMin,
                    breakBankMin = NextPrefs.breakBankMin(app),
                    extraDraft = extraDraft,
                ),
            )
            NextPrefs.setPendingGeminiBrief(app, brief)
            runCatching {
                val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("伴生 Gemini 简报", brief))
            }
        }
        val pm = app.packageManager
        val intent = pm.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            ?: pm.getLaunchIntentForPackage(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(intent) }
            true to "已注入${scenario.label}简报并拉起 Gemini"
        } else {
            false to "未检测到 Gemini App（简报已复制剪贴板）"
        }
    }
}
