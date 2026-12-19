package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushDeck
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FocusArbiterEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PushContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PushDestinationType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PushRouteDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QueuedAiPush
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FeaturePushActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ProactivePopupActivity
import java.util.Calendar
import java.util.TimeZone

/**
 * Unified Zero-Initiative Push Dispatcher:
 * 1) Consumes Gemini / PC-authored live popup payloads (`QueuedAiPush`) when available.
 * 2) Otherwise runs `FeaturePushDeck` across 5 interactive Feature Stages and 6 cognitive cards.
 */
object ProactivePushRouter {

    fun dispatchSmartPush(
        context: Context,
        triggerReasonOverride: String = "",
        forceStage: FeaturePushStage? = null,
        forceCognitiveKind: ProactiveCardKind? = null,
        depositBonusMin: Int = 0,
        rescueMode: Boolean = false,
        debriefMode: Boolean = false,
    ) {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val now = System.currentTimeMillis()
        val isAutoPush = forceStage == null && forceCognitiveKind == null && triggerReasonOverride.isBlank() && !rescueMode && !debriefMode
        if (isAutoPush) {
            if (YumaoPrefs.pushPausedUntilWallMs(app) > now) {
                db.logDispatchEvent(
                    channel = "auto_push_paused",
                    target = "推面暂停窗口内",
                    outcome = DispatchOutcome.OVERRIDDEN,
                    verdictText = "用户已开启 2 小时免打扰暂停",
                    nowWallMs = now,
                )
                return
            }
            val calGov = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
            val dayGov = YumaoDb.todayKey(now)
            val govCurfew = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                calGov.get(Calendar.HOUR_OF_DAY),
                calGov.get(Calendar.MINUTE),
                YumaoPrefs.nightCurfewPolicy(app),
                dayOfWeek = calGov.get(Calendar.DAY_OF_WEEK),
            )
            val inL0Gov = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
                .evaluateRecoveryWindow(YumaoPrefs.l0RecoveryUntilWallMs(app), now).active
            val persistentProactive = YumaoPrefs.persistentProactiveEnabled(app)
            val govDec = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.evaluate(
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernorInput(
                    priority = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchPriority.P3_AMBIENT_NUDGE,
                    sourceTag = "proactive_push_deck",
                    nowWallMs = now,
                    lastAnyProactiveWallMs = YumaoPrefs.lastGlobalProactiveWallMs(app),
                    proactiveCountToday = YumaoPrefs.todayGlobalProactiveCount(app, dayGov),
                    dailyCap = if (persistentProactive) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.PERSISTENT_DAILY_CAP else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_DAILY_CAP,
                    minGapMinutes = if (persistentProactive) io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.PERSISTENT_MIN_GAP_MIN else io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GlobalDispatchGovernorEngine.DEFAULT_MIN_GAP_MIN,
                    focusSliceRunning = YumaoPrefs.microBlockEndWallMs(app) > now,
                    breakPassActive = YumaoPrefs.tempUnfreezeUntilWallMs(app) > now,
                    geminiLiveOnline = AnchorA11yService.latestLiveOnline,
                    ownUiActive = AnchorA11yService.ownUiResumed || io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.isShowing,
                    inL0Recovery = inL0Gov,
                    curfewStage = govCurfew,
                    mutedUntilWallMs = YumaoPrefs.globalSchedulerMutedUntilWallMs(app),
                    unansweredPopupStreak = YumaoPrefs.unansweredPopupStreak(app),
                    persistentActiveMode = persistentProactive,
                ),
            )
            if (!govDec.allowed) {
                TelemetryBlackbox.recordEvent(app, "push_router_governor_${govDec.reasonCode}")
                return
            }
            YumaoPrefs.recordGlobalProactiveFire(app, dayGov, now, "proactive_push_deck", "定时智能触达")
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val today = YumaoDb.todayKey(now)
        val todaySum = db.summarizeDays(1).firstOrNull()
        val topReal = RealWorldTaskEngine.pickTopUrgentTask(db.listOpenRealTasks(20), now)
        val hasUrgent24h = topReal != null && topReal.dueWallMs <= now + 24 * 3600_000L
        val geminiMin = runCatching { GeminiLiveProbe.collectSnapshotSync(app).usage.todayMin }.getOrDefault(0)

        var queuedItem: QueuedAiPush? = null
        if (forceStage == null && forceCognitiveKind == null && !rescueMode && !debriefMode) {
            queuedItem = YumaoPrefs.popNextAiPush(app)
        }

        val decision = when {
            queuedItem != null -> routeForQueuedPush(queuedItem)
            forceStage != null -> PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = forceStage,
                historyKey = FeaturePushDeck.featureKey(forceStage),
                triggerBadge = triggerReasonOverride.ifBlank { forceStage.subtitle },
            )
            forceCognitiveKind != null -> PushRouteDecision(
                type = PushDestinationType.COGNITIVE_CARD,
                cognitiveKind = forceCognitiveKind,
                historyKey = FeaturePushDeck.cardKey(forceCognitiveKind),
                triggerBadge = triggerReasonOverride.ifBlank { "主动思考突击 · ${forceCognitiveKind.label}" },
            )
            else -> FeaturePushDeck.selectNextPush(
                PushContext(
                    hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                    todayCoreMin = todaySum?.coreInvestedMin ?: 0,
                    todayGreyMin = todaySum?.effectiveGreyZoneMin ?: 0,
                    geminiTodayMin = geminiMin,
                    breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
                    hasUrgentRealTask24h = hasUrgent24h,
                    morningKickoffDoneToday = YumaoPrefs.lastMorningKickoffDay(app) == today,
                    eveningSettledToday = YumaoPrefs.lastEveningSettlementDay(app) == today,
                    recentHistoryKeys = YumaoPrefs.recentPushHistory(app),
                    rollSeed = (now / 1000L).toInt(),
                ),
            )
        }

        val reasonText = triggerReasonOverride.ifBlank { decision.triggerBadge }
        YumaoPrefs.recordPushHistory(app, decision.historyKey)
        YumaoPrefs.setLastPopupDispatchedWallMs(app, now)
        val chName = when {
            queuedItem != null -> "ai_queued_push"
            decision.type == PushDestinationType.FEATURE_STAGE -> "feature_push"
            else -> "cognitive_popup"
        }
        val targetLabel = when {
            queuedItem != null -> queuedItem.title
            decision.featureStage != null -> decision.featureStage.label
            decision.cognitiveKind != null -> decision.cognitiveKind.label
            else -> "主动调度"
        }
        db.logDispatchEvent(
            channel = chName,
            target = targetLabel,
            outcome = DispatchOutcome.DISPATCHED,
            verdictText = reasonText,
            nowWallMs = now,
        )

        val launchIntent = buildLaunchIntent(app, decision, reasonText, depositBonusMin, rescueMode, debriefMode, queuedItem)
        val notifTitle = when {
            queuedItem != null -> "语锚 · ${queuedItem.title}"
            decision.type == PushDestinationType.FEATURE_STAGE && decision.featureStage != null -> "语锚 · ${decision.featureStage.label}"
            else -> "语锚 · 主动思考突击"
        }

        val pm = app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        val interactive = pm?.isInteractive ?: true
        val cameraProtectedNow = AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
            AnchorA11yService.latestFrontPackage,
            now,
            YumaoPrefs.blacklistPackages(app),
        )
        val sanctuaryMode = YumaoPrefs.sanctuaryMode(app)
        if (interactive && !AnchorA11yService.ownUiResumed && !AnchorA11yService.verificationOrQuizShowing && !cameraProtectedNow) {
            RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(app)
            val cardCode = when {
                queuedItem != null -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.GEMINI_HARVEST_EXEC.code
                decision.featureStage == FeaturePushStage.EVENING_SETTLEMENT -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.DAY_JOURNAL_RESULT.code
                decision.featureStage == FeaturePushStage.FOCUS_LAUNCHPAD -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.LEGO_QUEUE_EDIT.code
                decision.featureStage == FeaturePushStage.GEMINI_VOICE_STAGE -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.GEMINI_LIVE_BRIDGE.code
                decision.featureStage == FeaturePushStage.USAGE_RHYTHM_STUDIO -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.FOUR_BUCKET_RESULT.code
                decision.cognitiveKind == ProactiveCardKind.QUIZ_FLASH -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.ONE_QUIZ_SPARK.code
                decision.cognitiveKind == ProactiveCardKind.USAGE_MIRROR -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.FOUR_BUCKET_RESULT.code
                decision.cognitiveKind == ProactiveCardKind.REAL_TASK_PUSH -> io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.ONE_THOUGHT_HARVEST.code
                sanctuaryMode == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.OFF ->
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind.COGNITIVE_WARMUP.code
                else -> ""
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchWithCard(
                context = app,
                cardCode = cardCode,
                reason = queuedItem?.let { "${it.title} · ${it.body.take(40)}" } ?: reasonText,
            )
        } else if (interactive && WindowOverlayGuard.canRenderOverlay(app) && !AnchorA11yService.ownUiResumed && !cameraProtectedNow) {
            RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(app)
            val modalKind = FocusArbiterEngine.resolveContextualRewardKind(
                stageCode = decision.featureStage?.code,
                cognitiveKindName = decision.cognitiveKind?.name,
                triggerReason = reasonText,
                hasCustomPayload = queuedItem != null,
            )
            WindowOverlayGuard.showContextualRewardModal(
                context = app,
                kind = modalKind,
                badgeOverride = "智能触达 · ${targetLabel}",
                titleOverride = queuedItem?.title ?: targetLabel,
                bodyOverride = queuedItem?.body ?: reasonText,
            )
        } else {
            RefreezeAlarmReceiver.triggerGentleChimeAndVibrate(app)
            RefreezeAlarmReceiver.postPopupNotification(app, notifTitle, reasonText, launchIntent)
        }
    }

    fun launchPendingIfAny(context: Context): Boolean {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val rules = YumaoDb.get(app).rulesMap()
        if (ProactiveCardEngine.shouldSuppressPopup(
                nowWallMs = now,
                microBlockEndWallMs = YumaoPrefs.microBlockEndWallMs(app),
                tempBreakEndWallMs = YumaoPrefs.tempUnfreezeUntilWallMs(app),
                screenInteractive = true,
                rules = rules,
            )
        ) {
            return false
        }

        val pendingStageCode = YumaoPrefs.pendingFeatureStage(app)
        if (pendingStageCode.isNotBlank()) {
            YumaoPrefs.setPendingFeatureStage(app, "")
            val stage = FeaturePushStage.fromCode(pendingStageCode)
            dispatchSmartPush(
                app,
                triggerReasonOverride = "刚刚错过的「${stage.label}」已为你补推",
                forceStage = stage,
            )
            return true
        }

        val pendingMs = YumaoPrefs.pendingProactivePopupWallMs(app)
        if (pendingMs > 0L && (now - pendingMs) in 0L..(4 * 3600_000L)) {
            YumaoPrefs.setPendingProactivePopupWallMs(app, 0L)
            dispatchSmartPush(app, triggerReasonOverride = "熄屏期间错过的语锚直推，解锁即刻抵达")
            return true
        }
        return false
    }

    private fun routeForQueuedPush(q: QueuedAiPush): PushRouteDecision {
        return when (q.targetShell) {
            "focus" -> PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.FOCUS_LAUNCHPAD,
                historyKey = "ai:${q.id}",
                triggerBadge = "${q.title} · ${q.body.take(36)}",
            )
            "gemini" -> PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.GEMINI_VOICE_STAGE,
                historyKey = "ai:${q.id}",
                triggerBadge = "${q.title} · ${q.body.take(36)}",
            )
            "rhythm" -> PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.USAGE_RHYTHM_STUDIO,
                historyKey = "ai:${q.id}",
                triggerBadge = "${q.title} · ${q.body.take(36)}",
            )
            "radar" -> PushRouteDecision(
                type = PushDestinationType.COGNITIVE_CARD,
                cognitiveKind = ProactiveCardKind.RADAR_CHECK,
                historyKey = "ai:${q.id}",
                triggerBadge = "Gemini/跨端定制排雷 · ${q.title}",
            )
            "usage" -> PushRouteDecision(
                type = PushDestinationType.COGNITIVE_CARD,
                cognitiveKind = ProactiveCardKind.USAGE_MIRROR,
                historyKey = "ai:${q.id}",
                triggerBadge = "Gemini/跨端用时复盘 · ${q.title}",
            )
            "real" -> PushRouteDecision(
                type = PushDestinationType.COGNITIVE_CARD,
                cognitiveKind = ProactiveCardKind.REAL_TASK_PUSH,
                historyKey = "ai:${q.id}",
                triggerBadge = "Gemini/跨端现实催办 · ${q.title}",
            )
            else -> PushRouteDecision(
                type = PushDestinationType.COGNITIVE_CARD,
                cognitiveKind = ProactiveCardKind.DEBATE_CHALLENGE,
                historyKey = "ai:${q.id}",
                triggerBadge = "Gemini/跨端定制追问 · ${q.title}",
            )
        }
    }

    private fun buildLaunchIntent(
        app: Context,
        decision: PushRouteDecision,
        reasonText: String,
        depositBonusMin: Int,
        rescueMode: Boolean,
        debriefMode: Boolean,
        queuedItem: QueuedAiPush?,
    ): Intent {
        return if (decision.type == PushDestinationType.FEATURE_STAGE && decision.featureStage != null) {
            Intent(app, FeaturePushActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(FeaturePushActivity.EXTRA_STAGE, decision.featureStage.code)
                putExtra(FeaturePushActivity.EXTRA_TRIGGER_REASON, reasonText)
                if (depositBonusMin > 0) {
                    putExtra(FeaturePushActivity.EXTRA_DEPOSIT_BONUS_MIN, depositBonusMin)
                }
                if (debriefMode) {
                    putExtra(FeaturePushActivity.EXTRA_DEBRIEF_MODE, true)
                }
            }
        } else {
            Intent(app, ProactivePopupActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(ProactivePopupActivity.EXTRA_TRIGGER_REASON, reasonText)
                putExtra(ProactivePopupActivity.EXTRA_RESCUE_MODE, rescueMode)
                if (decision.cognitiveKind != null) {
                    putExtra(ProactivePopupActivity.EXTRA_FORCE_KIND, decision.cognitiveKind.name)
                }
                if (queuedItem != null) {
                    putExtra(ProactivePopupActivity.EXTRA_CUSTOM_BADGE, "● Gemini/跨端定制活卡片")
                    putExtra(ProactivePopupActivity.EXTRA_CUSTOM_TITLE, queuedItem.title)
                    putExtra(ProactivePopupActivity.EXTRA_CUSTOM_BODY, queuedItem.body)
                }
            }
        }
    }
}
