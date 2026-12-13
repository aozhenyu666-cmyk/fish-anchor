package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveTruthArbiter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SelfCheckDoctorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SelfCheckReport
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SelfCheckSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.util.concurrent.Executors

/**
 * V13.1 Asynchronous Runtime Self-Check Runner:
 * Probes permissions, Shizuku kernel state, live sensor hardware cross-truth, raw Gemini notifications,
 * harvester template pollution, and optional API connectivity ping in one pass.
 */
object RuntimeSelfCheckRunner {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoSelfCheck").apply { isDaemon = true }
    }

    fun runDiagnosticAsync(
        context: Context,
        pingApiIfConfigured: Boolean = false,
        onDone: (SelfCheckReport) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val now = System.currentTimeMillis()
            val pm = app.packageManager
            val pi = runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(app.packageName, 0)
                }
            }.getOrNull()
            val vName = pi?.versionName.orEmpty().ifBlank { "19.0.0-fish-anchor" }
            val vCode = if (pi != null) {
                if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
            } else 0L

            // Check & heal template pollution
            val rawAnchorPref = app.getSharedPreferences("yumao_v7_prefs", Context.MODE_PRIVATE)
                .getString("v12_pinned_focus_12", "").orEmpty()
            val corruptedAnchor = GeminiBridgeParser.isTemplatePlaceholderLine(rawAnchorPref) || rawAnchorPref == "专注(或网课互斥"
            val rawContractPref = app.getSharedPreferences("yumao_v7_prefs", Context.MODE_PRIVATE)
                .getString("v12_active_dispatch_json", "").orEmpty()
            val corruptedContract = rawContractPref.isNotBlank() && GeminiBridgeParser.decodeDispatchOrder(rawContractPref) == null
            val healedAnchor = YumaoPrefs.pinnedFocusAnchor12(app)
            YumaoPrefs.activeDynamicContractJson(app)

            val hw = AnchorLiveSignalSensor.collectSync(app)
            val truth = LiveTruthArbiter.resolveHardwareVerifiedLive(
                kernelMicActive = hw.kernelMicActive,
                kernelCameraActive = hw.kernelCameraActive,
                kernelScreenActive = hw.kernelScreenActive,
                kernelFgsLiveActive = hw.kernelFgsLiveActive,
                shizukuKernelUsed = hw.shizukuKernelUsed,
                micRecording = hw.micRecording,
                voicePlayback = hw.voicePlayback,
                audioInComm = hw.audioInComm,
                cameraBusy = hw.cameraBusy,
                virtualDisplayActive = hw.virtualDisplayActive,
                a11yShareChip = hw.a11yShareChip,
                a11yGeminiOverlay = hw.a11yGeminiOverlay,
                notifLiveActive = hw.notifLiveActive,
                notifScreenShareActive = hw.notifScreenShareActive,
                notifCameraActive = hw.notifCameraActive,
                guidedVisionButtonState = hw.guidedVisionState,
                idleWithoutHardwareSec = hw.idleWithoutHardwareSec,
            )

            val organs = AnchorA11yService.detectedOrganPackages.toList()
            val leakedOrgans = organs.filter { pkg ->
                val isKnown = pkg in ProtectedAppPolicy.MEDIA_AND_VERIFY_PACKAGES
                val isSys = runCatching {
                    val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                    else @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
                    (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                }.getOrDefault(false)
                !isKnown && !isSys
            }

            val apiKeySet = YumaoPrefs.apiKey(app).isNotBlank()
            var apiOk: Boolean? = YumaoApiAgent.lastApiProbeOk
            var apiNote = YumaoApiAgent.lastApiProbeNote
            if (pingApiIfConfigured && apiKeySet) {
                val t0 = System.currentTimeMillis()
                val (ok, raw, err) = YumaoApiAgent.callChatCompletions(
                    baseUrl = YumaoPrefs.apiBaseUrl(app),
                    apiKey = YumaoPrefs.apiKey(app),
                    model = YumaoPrefs.apiModel(app),
                    messages = listOf(mapOf("role" to "user", "content" to "OK")),
                )
                val rtt = (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
                apiOk = ok
                apiNote = if (ok) "实测成功 · ${rtt}ms · ${raw.take(12)}" else "失败(${rtt}ms): $err"
            }

            val (shizukuOk, shizukuCode) = EntertainmentFreezeController.isShizukuReady()
            val powerMgr = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val idleSince = YumaoPrefs.idleAnchorWallMs(app)
            val idleMin = if (idleSince > 0L && now > idleSince) ((now - idleSince) / 60_000L).toInt() else 0
            val dayKeyNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb.todayKey(now)
            val doneSlots = runCatching { io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb.get(app).countTodayVerificationUnits(dayKeyNow).first }.getOrDefault(0)
            val ratio = YumaoPrefs.geminiLiveToTextRatio(app)
            val qSnap = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine.evaluateTextModeGate(
                todayLiveSec = YumaoPrefs.todayLiveOnlineSec(app),
                todayGeminiTextUsedSec = YumaoPrefs.todayGeminiTextUsedSec(app),
                verifiedSlotsToday = doneSlots,
                ratioLiveToText = ratio,
                enabled = YumaoPrefs.geminiTextQuotaGuardEnabled(app),
            )
            val pcSyncFresh = now - YumaoPrefs.lastBridgeSyncWallMs(app) in 0L..300_000L

            val snap = SelfCheckSnapshot(
                versionName = vName,
                versionCode = vCode,
                nowWallMs = now,
                dayPhase = GeminiLiveProbe.resolveCurrentDayPhase(app, now),
                wartimeOverrideActive = YumaoPrefs.isForceStudyOverrideActive(app, now),
                lockDecision = EntertainmentFreezeController.evaluateCurrentDefensiveLock(app),
                a11yEnabled = AnchorA11yService.isEnabledInSettings(app),
                watchdogAlive = AnchorA11yService.watchdogAlive,
                a11yGuardSwitchOn = YumaoPrefs.a11yGuardEnabled(app),
                frontPackage = AnchorA11yService.latestFrontPackage.orEmpty(),
                detectedImeCount = AnchorA11yService.detectedImePackages.size,
                detectedOrganPackages = organs,
                leakedThirdPartyOrganPackages = leakedOrgans,
                shizukuReady = shizukuOk,
                shizukuStatus = if (shizukuOk) EntertainmentFreezeController.lastStatus else shizukuCode,
                notifListenerGranted = AnchorLiveNotifListener.isPermissionGranted(app),
                notifListenerConnected = AnchorLiveNotifListener.connected,
                rawGeminiNotifications = AnchorLiveNotifListener.lastGeminiNotifRawDetails,
                liveTruthVerdict = truth,
                guidedVisionState = AnchorA11yService.guidedVisionButtonState,
                apiConfigured = apiKeySet,
                apiModel = YumaoPrefs.apiModel(app),
                apiProbeOk = apiOk,
                apiProbeNote = apiNote,
                overlayReady = RefreezeAlarmReceiver.canDrawOverlays(app),
                exactAlarmReady = RefreezeAlarmReceiver.canScheduleExactAlarms(app),
                batteryIgnored = powerMgr?.isIgnoringBatteryOptimizations(app.packageName) == true,
                escalationStageLevel = YumaoPrefs.escalationStage(app),
                idleMinutes = idleMin,
                fastTestEnabled = YumaoPrefs.fastTestEscalationEnabled(app),
                corruptedAnchorDetected = corruptedAnchor,
                corruptedContractDetected = corruptedContract,
                pinnedFocusAnchor = healedAnchor,
                safBound = YumaoPrefs.obsidianSafTreeUri(app).isNotBlank(),
                obsidianSyncStatus = YumaoPrefs.lastObsidianAutoWriteStatus(app),
                mediaPermissionState = ScreenshotHandoffHelper.checkMediaReadAccess(app).code,
                pcBridgeReachable = pcSyncFresh,
                geminiTextQuotaSummary = "Live ${qSnap.todayLiveSec / 60}m→文字余 ${qSnap.remainingTextSec / 60}m(${ratio}:1)",
                schedulerNudgesToday = YumaoPrefs.todayGlobalProactiveCount(app, dayKeyNow),
                schedulerDailyCap = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_DAILY_CAP,
                lastGovernorSkipNote = YumaoPrefs.lastGlobalProactiveSummary(app),
            )
            onDone(SelfCheckDoctorEngine.evaluate(snap))
        }
    }
}
