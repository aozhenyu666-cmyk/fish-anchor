package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class AnchorState(val label: String) {
    IDLE_STANDBY("底网硬锁待命"),
    SILENCE_3M("强制静默清脑"),
    GEMINI_PLAN_PASS("Gemini 定计划窗"),
    FOCUS_BLOCK("专注执行当前块"),
    GEMINI_VERIFY_PASS("Gemini 交图验收窗"),
    REWARD_PASS("验收放行通行证"),
    FREE_WINDOW("合法放风绿洲"),
    GEMINI_LIVE_WATCH("Gemini Live 实时盯梢"),
    FALLBACK_TASK("固定保底任务"),
    EMERGENCY_3M("15秒应急临时放行"),
    EXAM_SESSION("考场封场"),
    DEFENSE_AUDIT("汇报答辩"),
}

enum class AnchorAction {
    NONE,
    SHOW_LOCK_OR_SILENCE,
    AUTO_LAUNCH_GEMINI_PLAN,
    AUTO_LAUNCH_GEMINI_VERIFY,
    REFREEZE_AND_START_SILENCE,
    REFREEZE_ONLY,
    UNFREEZE_FOR_FREE_WINDOW,
    FREE_WINDOW_ENDED_REFREEZE_SILENCE,
    EXPIRE_PERMIT_REFREEZE,
    SHOW_PROACTIVE_POPUP,
    SHOW_EXAM_HEARTBEAT,
    START_DEFENSE_AUDIT,
    REPROMPT_WAKE_PROOF,
    SCHEDULE_RETRY_SILENCE_15M,
    PULL_LIVE,
    RECONNECT_LIVE_DIRECT,
    HEADSET_ACOUSTIC_RECALL,
    MEDIA_COMPANION_DWELL_WARN,
}

data class AnchorRuntimeState(
    val state: AnchorState = AnchorState.IDLE_STANDBY,
    val stateEndsElapsedMs: Long = 0L,
    val geminiWindowStartedElapsedMs: Long = 0L,
    val activeWindowCode: String = "",
    val geminiCooldownUntilElapsedMs: Long = 0L,
    val consecutiveEmptyHanded: Int = 0,
    val retrySilenceAtElapsedMs: Long = 0L,
    val collisionTimesElapsedMs: List<Long> = emptyList(),
    val violationEnteredElapsedMs: Long = 0L,
    val connectingUntilElapsedMs: Long = 0L,
    val lastLiveOnlineElapsedMs: Long = 0L,
    val lastAutoPullElapsedMs: Long = 0L,
    val lastHeadsetRecallElapsedMs: Long = 0L,
    val mediaCompanionEnteredElapsedMs: Long = 0L,
    val lastMediaWarnElapsedMs: Long = 0L,
    val lastTriggeredScheduleKey: String = "",
    val nextRandomPulseElapsedMs: Long = 0L,
    val nextProactivePopupElapsedMs: Long = 0L,
    val fallbackSolvedCount: Int = 0,
    val fallbackFocusEndsElapsedMs: Long = 0L,
    val activePermitPkg: String = "",
    val activePermitEndsElapsedMs: Long = 0L,
    val permitCooldownsElapsedMs: Map<String, Long> = emptyMap(),
    val permitsUsedDay: String = "",
    val permitsUsedToday: Int = 0,
    val lastReason: String = "init",
    // V6.0 Autonomous Governance Hub (Exam & Defense + Dynamic Modals)
    val examTitle: String = "",
    val examAllowedPkgs: List<String> = emptyList(),
    val examCheckpoints: List<String> = emptyList(),
    val nextExamHeartbeatElapsedMs: Long = 0L,
    val consecutiveModalSkips: Int = 0,
    val pendingModalJson: String = "",
    // V6.2 Zero-Willpower Full-Day Autopilot & Physical Wake-Proof
    val autopilotDayKey: String = "",
    val triggeredAutopilotSlotIds: List<String> = emptyList(),
    val missedSlotsToday: Int = 0,
    val pendingWakeProofTitle: String = "",
    val wakeProofAttempts: Int = 0,
    val wakeProofRepromptElapsedMs: Long = 0L,
    val autopilotLastTriggeredElapsedMs: Long = 0L,
)

data class AnchorTickInput(
    val nowElapsedMs: Long,
    val nowWallMs: Long,
    val dtSec: Int,
    val dayKey: String,
    val minuteOfDay: Int,
    val config: AnchorConfig,
    val runtime: AnchorRuntimeState,
    val signals: LiveSignalsSnapshot,
    val hasActivePlan: Boolean = false,
    val currentBlockDurationMin: Int = 30,
    val ownPackage: String,
    val ownUiResumed: Boolean,
    val calibratorShowing: Boolean,
    val automatorRunning: Boolean = false,
)

data class AnchorTickOutput(
    val nextRuntime: AnchorRuntimeState,
    val action: AnchorAction,
    val blockedPackage: String? = null,
    val accrueLiveEffectiveSec: Int = 0,
    val recordEmptyHanded: Boolean = false,
    val recordSilenceFlip: Boolean = false,
    val recordIntercept: Boolean = false,
    val reason: String = "",
)

/**
 * Pure JVM-testable V5.2 state machine (6-stage rhythm + Live + Fallback + 15s Emergency):
 * - Idempotent Gemini 10m singleton windows (never reset countdown or CODE on re-entry).
 * - 1500ms foreground violation debounce during Gemini windows (prevents Bard/GSA/Camera false-locks).
 * - Automatic 3m silence push -> Gemini plan or Focus block -> Gemini verify -> Reward -> Refreeze & next silence.
 */
object AnchorStateMachine {
    const val GEMINI_VIOLATION_DEBOUNCE_MS = 1_500L
    const val WAKE_PROOF_REPROMPT_MS = 5 * 60_000L
    const val MAX_WAKE_PROOF_ATTEMPTS = 3

    fun isGeminiInCooldown(runtime: AnchorRuntimeState, nowElapsedMs: Long): Boolean =
        runtime.geminiCooldownUntilElapsedMs > nowElapsedMs

    fun geminiCooldownRemainingSec(runtime: AnchorRuntimeState, nowElapsedMs: Long): Int =
        ((runtime.geminiCooldownUntilElapsedMs - nowElapsedMs).coerceAtLeast(0L) / 1000L).toInt()

    fun stateRemainingSec(runtime: AnchorRuntimeState, nowElapsedMs: Long): Int =
        ((runtime.stateEndsElapsedMs - nowElapsedMs).coerceAtLeast(0L) / 1000L).toInt()

    fun isGeminiWindowState(state: AnchorState): Boolean =
        state == AnchorState.GEMINI_PLAN_PASS ||
            state == AnchorState.GEMINI_VERIFY_PASS ||
            state == AnchorState.GEMINI_LIVE_WATCH

    fun enterSilence3m(runtime: AnchorRuntimeState, nowElapsedMs: Long, config: AnchorConfig, reason: String): AnchorRuntimeState {
        val norm = config.normalized()
        val nextPulse = if (norm.randomSilenceEnabled) {
            RandomPulsePolicy.computeNextPulseElapsedMs(nowElapsedMs, norm)
        } else {
            0L
        }
        return runtime.copy(
            state = AnchorState.SILENCE_3M,
            stateEndsElapsedMs = nowElapsedMs + norm.silenceDurationSec * 1000L,
            geminiWindowStartedElapsedMs = 0L,
            activeWindowCode = "",
            retrySilenceAtElapsedMs = 0L,
            collisionTimesElapsedMs = emptyList(),
            violationEnteredElapsedMs = 0L,
            connectingUntilElapsedMs = 0L,
            mediaCompanionEnteredElapsedMs = 0L,
            nextRandomPulseElapsedMs = nextPulse,
            lastReason = reason,
        )
    }

    /**
     * Strictly idempotent singleton entry for GEMINI_PLAN_PASS / GEMINI_VERIFY_PASS:
     * If already in `targetState` with `stateEndsElapsedMs > nowElapsedMs`, preserves countdown & activeWindowCode!
     */
    fun enterOrResumeGeminiWindow(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        targetState: AnchorState,
        durationMin: Int,
        code: String,
        reason: String = targetState.name.lowercase(),
    ): AnchorRuntimeState {
        if (runtime.state == targetState && runtime.stateEndsElapsedMs > nowElapsedMs) {
            return runtime.copy(
                connectingUntilElapsedMs = nowElapsedMs + 15_000L,
                violationEnteredElapsedMs = 0L,
            )
        }
        return runtime.copy(
            state = targetState,
            stateEndsElapsedMs = nowElapsedMs + durationMin.coerceIn(1, 30) * 60_000L,
            geminiWindowStartedElapsedMs = nowElapsedMs,
            activeWindowCode = code.trim().uppercase(),
            retrySilenceAtElapsedMs = 0L,
            violationEnteredElapsedMs = 0L,
            connectingUntilElapsedMs = nowElapsedMs + 15_000L,
            mediaCompanionEnteredElapsedMs = 0L,
            lastReason = reason,
        )
    }

    fun enterFocusBlock(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        durationMin: Int,
        reason: String = "focus_block_active",
    ): AnchorRuntimeState = runtime.copy(
        state = AnchorState.FOCUS_BLOCK,
        stateEndsElapsedMs = nowElapsedMs + durationMin.coerceIn(5, 180) * 60_000L,
        geminiWindowStartedElapsedMs = 0L,
        activeWindowCode = "",
        retrySilenceAtElapsedMs = 0L,
        violationEnteredElapsedMs = 0L,
        connectingUntilElapsedMs = 0L,
        mediaCompanionEnteredElapsedMs = 0L,
        lastReason = reason,
    )

    fun enterGeminiLiveWatch(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        config: AnchorConfig,
        durationMin: Int = config.liveWatchDurationMin,
        reason: String = "gemini_live_watch",
    ): AnchorRuntimeState = runtime.copy(
        state = AnchorState.GEMINI_LIVE_WATCH,
        stateEndsElapsedMs = nowElapsedMs + durationMin.coerceIn(5, 90) * 60_000L,
        geminiWindowStartedElapsedMs = nowElapsedMs,
        connectingUntilElapsedMs = nowElapsedMs + config.normalized().connectingWindowSec * 1000L,
        lastAutoPullElapsedMs = nowElapsedMs,
        violationEnteredElapsedMs = 0L,
        mediaCompanionEnteredElapsedMs = 0L,
        lastReason = reason,
    )

    fun enterFallbackTask(runtime: AnchorRuntimeState, nowElapsedMs: Long, config: AnchorConfig): AnchorRuntimeState =
        runtime.copy(
            state = AnchorState.FALLBACK_TASK,
            stateEndsElapsedMs = 0L,
            geminiWindowStartedElapsedMs = 0L,
            activeWindowCode = "",
            retrySilenceAtElapsedMs = 0L,
            violationEnteredElapsedMs = 0L,
            fallbackSolvedCount = 0,
            fallbackFocusEndsElapsedMs = nowElapsedMs + config.normalized().fallbackFocusMin * 60_000L,
            lastReason = "fallback_task",
        )

    fun enterRewardPass(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        rewardMin: Int,
        reason: String = "receipt_verified",
    ): AnchorRuntimeState {
        val nextState = if (rewardMin > 0) AnchorState.REWARD_PASS else AnchorState.IDLE_STANDBY
        val endsAt = if (rewardMin > 0) nowElapsedMs + rewardMin * 60_000L else 0L
        return runtime.copy(
            state = nextState,
            stateEndsElapsedMs = endsAt,
            geminiWindowStartedElapsedMs = 0L,
            activeWindowCode = "",
            consecutiveEmptyHanded = 0,
            geminiCooldownUntilElapsedMs = 0L,
            retrySilenceAtElapsedMs = 0L,
            violationEnteredElapsedMs = 0L,
            connectingUntilElapsedMs = 0L,
            mediaCompanionEnteredElapsedMs = 0L,
            pendingWakeProofTitle = "",
            wakeProofAttempts = 0,
            wakeProofRepromptElapsedMs = 0L,
            lastReason = reason,
        )
    }

    fun enterEmergency3m(runtime: AnchorRuntimeState, nowElapsedMs: Long, config: AnchorConfig): AnchorRuntimeState =
        runtime.copy(
            state = AnchorState.EMERGENCY_3M,
            stateEndsElapsedMs = nowElapsedMs + config.normalized().emergencyDurationMin * 60_000L,
            violationEnteredElapsedMs = 0L,
            connectingUntilElapsedMs = 0L,
            lastReason = "emergency_15s_valve",
        )

    fun finishLiveToVerifyWindow(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        config: AnchorConfig,
        code: String = "",
    ): AnchorRuntimeState = enterOrResumeGeminiWindow(
        runtime = runtime,
        nowElapsedMs = nowElapsedMs,
        targetState = AnchorState.GEMINI_VERIFY_PASS,
        durationMin = config.normalized().geminiPassDurationMin,
        code = code.ifBlank { runtime.activeWindowCode },
        reason = "live_ended_to_verify",
    )

    fun completeFallbackSuccess(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        config: AnchorConfig,
    ): AnchorRuntimeState = enterRewardPass(
        runtime = runtime.copy(fallbackSolvedCount = 0, fallbackFocusEndsElapsedMs = 0L),
        nowElapsedMs = nowElapsedMs,
        rewardMin = config.normalized().fallbackRewardMin,
        reason = "fallback_completed",
    )

    fun enterPureBrick(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        minutes: Int,
        config: AnchorConfig,
        reason: String = "brain_brick_screen",
    ): AnchorRuntimeState {
        val norm = config.normalized()
        val clampedMin = minutes.coerceIn(3, norm.pureBrickMaxMin)
        return runtime.copy(
            state = AnchorState.SILENCE_3M,
            stateEndsElapsedMs = nowElapsedMs + clampedMin * 60_000L,
            geminiWindowStartedElapsedMs = 0L,
            activeWindowCode = "",
            retrySilenceAtElapsedMs = 0L,
            collisionTimesElapsedMs = emptyList(),
            violationEnteredElapsedMs = 0L,
            connectingUntilElapsedMs = 0L,
            mediaCompanionEnteredElapsedMs = 0L,
            pendingWakeProofTitle = "",
            wakeProofAttempts = 0,
            wakeProofRepromptElapsedMs = 0L,
            lastReason = reason,
        )
    }

    fun enterExamSession(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        minutes: Int,
        title: String,
        allowedPkgs: List<String>,
        checkpoints: List<String>,
        config: AnchorConfig,
        reason: String = "exam_session_started",
    ): AnchorRuntimeState {
        val norm = config.normalized()
        val durMin = (if (minutes <= 0) norm.examDefaultMin else minutes).coerceIn(10, norm.examHardCapMin)
        val hbMs = nowElapsedMs + norm.examHeartbeatIntervalMin * 60_000L
        return runtime.copy(
            state = AnchorState.EXAM_SESSION,
            stateEndsElapsedMs = nowElapsedMs + durMin * 60_000L,
            geminiWindowStartedElapsedMs = 0L,
            activeWindowCode = "",
            retrySilenceAtElapsedMs = 0L,
            violationEnteredElapsedMs = 0L,
            connectingUntilElapsedMs = 0L,
            mediaCompanionEnteredElapsedMs = 0L,
            examTitle = title.ifBlank { "考场封场 (${durMin}m)" }.take(80),
            examAllowedPkgs = allowedPkgs.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            examCheckpoints = checkpoints.map { it.trim() }.filter { it.isNotEmpty() }.take(4),
            nextExamHeartbeatElapsedMs = hbMs,
            lastReason = reason,
        )
    }

    fun enterDefenseAudit(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        reason: String = "defense_audit_required",
    ): AnchorRuntimeState = runtime.copy(
        state = AnchorState.DEFENSE_AUDIT,
        stateEndsElapsedMs = 0L,
        nextExamHeartbeatElapsedMs = 0L,
        geminiWindowStartedElapsedMs = nowElapsedMs,
        violationEnteredElapsedMs = 0L,
        lastReason = reason,
    )

    fun effectiveActivePermitPkg(runtime: AnchorRuntimeState, nowElapsedMs: Long): String =
        if (runtime.activePermitPkg.isNotBlank() && runtime.activePermitEndsElapsedMs > nowElapsedMs) {
            runtime.activePermitPkg
        } else ""

    fun canGrantPermit(
        runtime: AnchorRuntimeState,
        pkg: String,
        dayKey: String,
        nowElapsedMs: Long,
        config: AnchorConfig,
    ): Pair<Boolean, String> {
        val norm = config.normalized()
        if (!PackageFreezePolicy.isPermitEligible(pkg, norm)) {
            return false to "$pkg 属于 L1 死锁黑名单或受保护系统包，禁止特批"
        }
        val used = if (runtime.permitsUsedDay == dayKey) runtime.permitsUsedToday else 0
        if (used >= norm.permitDailyCap) {
            return false to "今日高危特批已达上限（$used/${norm.permitDailyCap} 次）"
        }
        val cooldownEnd = runtime.permitCooldownsElapsedMs[pkg] ?: 0L
        if (cooldownEnd > nowElapsedMs) {
            val remMin = (((cooldownEnd - nowElapsedMs) + 59_999L) / 60_000L).toInt()
            return false to "$pkg 冷却中，还需等待 ${remMin} 分钟后才可再次申请"
        }
        return true to "ok"
    }

    fun enterPermit(
        runtime: AnchorRuntimeState,
        pkg: String,
        minutes: Int,
        dayKey: String,
        nowElapsedMs: Long,
        config: AnchorConfig,
    ): AnchorRuntimeState {
        val norm = config.normalized()
        val durMin = minutes.coerceIn(1, norm.permitMaxMin)
        val used = if (runtime.permitsUsedDay == dayKey) runtime.permitsUsedToday + 1 else 1
        val endMs = nowElapsedMs + durMin * 60_000L
        val cooldownAt = endMs + norm.permitSameAppCooldownMin * 60_000L
        return runtime.copy(
            activePermitPkg = pkg.trim(),
            activePermitEndsElapsedMs = endMs,
            permitCooldownsElapsedMs = runtime.permitCooldownsElapsedMs + (pkg.trim() to cooldownAt),
            permitsUsedDay = dayKey,
            permitsUsedToday = used,
            lastReason = "permit_${pkg.substringAfterLast('.')}_${durMin}m",
        )
    }

    fun clearExpiredPermit(runtime: AnchorRuntimeState): AnchorRuntimeState =
        runtime.copy(
            activePermitPkg = "",
            activePermitEndsElapsedMs = 0L,
            lastReason = "permit_expired_refrozen",
        )

    fun evaluateTick(input: AnchorTickInput): AnchorTickOutput {
        val cfg = input.config.normalized()
        var rt = input.runtime
        val now = input.nowElapsedMs
        val dt = input.dtSec.coerceIn(0, 30)

        if (!cfg.lockEnabled) {
            return AnchorTickOutput(
                nextRuntime = rt.copy(lastReason = "lock_disabled"),
                action = AnchorAction.NONE,
                reason = "lock_disabled",
            )
        }

        // V6.2 Daily autopilot rollover & wake-proof reprompt watchdog (5m cadence up to 3 attempts)
        if (rt.autopilotDayKey.isNotBlank() && rt.autopilotDayKey != input.dayKey) {
            rt = rt.copy(
                autopilotDayKey = input.dayKey,
                triggeredAutopilotSlotIds = emptyList(),
                missedSlotsToday = 0,
                pendingWakeProofTitle = "",
                wakeProofAttempts = 0,
                wakeProofRepromptElapsedMs = 0L,
                autopilotLastTriggeredElapsedMs = 0L,
            )
        } else if (rt.autopilotDayKey.isBlank()) {
            rt = rt.copy(autopilotDayKey = input.dayKey)
        }

        if (rt.pendingWakeProofTitle.isNotBlank() && rt.wakeProofRepromptElapsedMs in 1L..now) {
            if (rt.wakeProofAttempts >= MAX_WAKE_PROOF_ATTEMPTS) {
                val cleared = rt.copy(
                    pendingWakeProofTitle = "",
                    wakeProofAttempts = 0,
                    wakeProofRepromptElapsedMs = 0L,
                    missedSlotsToday = rt.missedSlotsToday + 1,
                    lastReason = "wake_proof_missed_slot",
                )
                return AnchorTickOutput(
                    nextRuntime = cleared,
                    action = AnchorAction.NONE,
                    reason = "wake_proof_missed_slot",
                )
            }
            val nextAttempt = rt.wakeProofAttempts + 1
            val reprompted = rt.copy(
                wakeProofAttempts = nextAttempt,
                wakeProofRepromptElapsedMs = now + WAKE_PROOF_REPROMPT_MS,
                lastReason = "wake_proof_reprompt_$nextAttempt",
            )
            return AnchorTickOutput(
                nextRuntime = reprompted,
                action = AnchorAction.REPROMPT_WAKE_PROOF,
                reason = reprompted.lastReason,
            )
        }

        // 0. Check L3 high-risk gray-zone permit expiration first
        if (rt.activePermitPkg.isNotBlank() && rt.activePermitEndsElapsedMs > 0L && now >= rt.activePermitEndsElapsedMs) {
            val expiredPkg = rt.activePermitPkg
            val cleared = clearExpiredPermit(rt)
            return AnchorTickOutput(
                nextRuntime = cleared,
                action = AnchorAction.EXPIRE_PERMIT_REFREEZE,
                blockedPackage = expiredPkg,
                reason = "permit_expired:$expiredPkg",
            )
        }

        // 0b. 3-Color Rhythm Free Window transitions (Green Oasis vs Red Night Hard Lock)
        val activeFree = FreeWindowPolicy.activeFreeWindow(input.minuteOfDay, cfg)
        if (activeFree != null) {
            if (rt.state == AnchorState.IDLE_STANDBY || rt.state == AnchorState.FOCUS_BLOCK || rt.state == AnchorState.SILENCE_3M) {
                val freeRt = rt.copy(
                    state = AnchorState.FREE_WINDOW,
                    stateEndsElapsedMs = 0L,
                    violationEnteredElapsedMs = 0L,
                    lastReason = "free_window_${activeFree.format()}",
                )
                return AnchorTickOutput(
                    nextRuntime = freeRt,
                    action = AnchorAction.UNFREEZE_FOR_FREE_WINDOW,
                    reason = freeRt.lastReason,
                )
            }
        } else if (rt.state == AnchorState.FREE_WINDOW) {
            val nextSilence = enterSilence3m(rt, now, cfg, reason = "free_window_ended_refreeze")
            return AnchorTickOutput(
                nextRuntime = nextSilence,
                action = AnchorAction.FREE_WINDOW_ENDED_REFREEZE_SILENCE,
                recordSilenceFlip = true,
                reason = "free_window_ended_refreeze",
            )
        }

        // 1. IDLE_STANDBY proactive triggers (scheduled silence, 15m retry silence, random pulse)
        if (rt.state == AnchorState.IDLE_STANDBY) {
            val matchedMinute = cfg.scheduledSilenceMinutes.firstOrNull { schedMin ->
                input.minuteOfDay in schedMin..(schedMin + 1)
            }
            if (matchedMinute != null) {
                val key = "${input.dayKey}:$matchedMinute"
                if (rt.lastTriggeredScheduleKey != key) {
                    val nextRt = enterSilence3m(
                        rt.copy(lastTriggeredScheduleKey = key),
                        now,
                        cfg,
                        reason = "scheduled_silence_${AnchorConfig.formatMinutesOfDay(matchedMinute)}",
                    )
                    return AnchorTickOutput(
                        nextRuntime = nextRt,
                        action = AnchorAction.SHOW_LOCK_OR_SILENCE,
                        recordSilenceFlip = true,
                        reason = nextRt.lastReason,
                    )
                }
            }

            if (rt.retrySilenceAtElapsedMs > 0L && now >= rt.retrySilenceAtElapsedMs) {
                val nextRt = enterSilence3m(rt, now, cfg, reason = "empty_handed_15m_retry")
                return AnchorTickOutput(
                    nextRuntime = nextRt,
                    action = AnchorAction.SHOW_LOCK_OR_SILENCE,
                    recordSilenceFlip = true,
                    reason = "empty_handed_15m_retry",
                )
            }

            if (RandomPulsePolicy.shouldTriggerRandomSilence(
                    state = rt.state,
                    minuteOfDay = input.minuteOfDay,
                    nowElapsedMs = now,
                    nextRandomPulseElapsedMs = rt.nextRandomPulseElapsedMs,
                    config = cfg,
                    screenOn = input.signals.screenOn,
                )
            ) {
                val nextRt = enterSilence3m(rt, now, cfg, reason = "random_silence_pulse")
                return AnchorTickOutput(
                    nextRuntime = nextRt,
                    action = AnchorAction.SHOW_LOCK_OR_SILENCE,
                    recordSilenceFlip = true,
                    reason = "random_silence_pulse",
                )
            }
        }

        // 2. State countdown completions (strict monotonic elapsedMs)
        when (rt.state) {
            AnchorState.SILENCE_3M -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    return if (input.hasActivePlan) {
                        val focusRt = enterFocusBlock(rt, now, input.currentBlockDurationMin, reason = "silence_to_focus_block")
                        AnchorTickOutput(
                            nextRuntime = focusRt,
                            action = AnchorAction.SHOW_LOCK_OR_SILENCE,
                            reason = "silence_to_focus_block",
                        )
                    } else {
                        val planRt = enterOrResumeGeminiWindow(
                            rt,
                            now,
                            AnchorState.GEMINI_PLAN_PASS,
                            cfg.geminiPassDurationMin,
                            code = "",
                            reason = "silence_auto_push_gemini_plan",
                        )
                        AnchorTickOutput(
                            nextRuntime = planRt,
                            action = AnchorAction.AUTO_LAUNCH_GEMINI_PLAN,
                            reason = "silence_auto_push_gemini_plan",
                        )
                    }
                }
            }

            AnchorState.FOCUS_BLOCK -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    val verifyRt = enterOrResumeGeminiWindow(
                        rt,
                        now,
                        AnchorState.GEMINI_VERIFY_PASS,
                        cfg.geminiPassDurationMin,
                        code = "",
                        reason = "focus_block_done_to_verify",
                    )
                    return AnchorTickOutput(
                        nextRuntime = verifyRt,
                        action = AnchorAction.AUTO_LAUNCH_GEMINI_VERIFY,
                        reason = "focus_block_done_to_verify",
                    )
                }
            }

            AnchorState.GEMINI_PLAN_PASS,
            AnchorState.GEMINI_VERIFY_PASS -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    val nextEmpty = rt.consecutiveEmptyHanded + 1
                    val hitLimit = nextEmpty >= cfg.emptyHandedLimit
                    val cooldownUntil = if (hitLimit) now + cfg.geminiCooldownMin * 60_000L else rt.geminiCooldownUntilElapsedMs
                    val retryAt = if (hitLimit) 0L else now + cfg.retrySilenceDelayMin * 60_000L
                    val nextRt = rt.copy(
                        state = AnchorState.IDLE_STANDBY,
                        stateEndsElapsedMs = 0L,
                        geminiWindowStartedElapsedMs = 0L,
                        activeWindowCode = "",
                        consecutiveEmptyHanded = if (hitLimit) 0 else nextEmpty,
                        geminiCooldownUntilElapsedMs = cooldownUntil,
                        retrySilenceAtElapsedMs = retryAt,
                        violationEnteredElapsedMs = 0L,
                        mediaCompanionEnteredElapsedMs = 0L,
                        lastReason = if (hitLimit) "gemini_empty_handed_cooldown" else "gemini_pass_expired_empty_retry_15m",
                    )
                    return AnchorTickOutput(
                        nextRuntime = nextRt,
                        action = if (hitLimit) AnchorAction.SHOW_LOCK_OR_SILENCE else AnchorAction.SCHEDULE_RETRY_SILENCE_15M,
                        recordEmptyHanded = true,
                        reason = nextRt.lastReason,
                    )
                }
            }

            AnchorState.REWARD_PASS -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    val nextSilence = enterSilence3m(rt, now, cfg, reason = "reward_expired_next_cycle")
                    return AnchorTickOutput(
                        nextRuntime = nextSilence,
                        action = AnchorAction.REFREEZE_AND_START_SILENCE,
                        recordSilenceFlip = true,
                        reason = "reward_expired_next_cycle",
                    )
                }
            }

            AnchorState.EMERGENCY_3M -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    val nextIdle = rt.copy(
                        state = AnchorState.IDLE_STANDBY,
                        stateEndsElapsedMs = 0L,
                        violationEnteredElapsedMs = 0L,
                        lastReason = "emergency_expired",
                    )
                    return AnchorTickOutput(
                        nextRuntime = nextIdle,
                        action = AnchorAction.REFREEZE_ONLY,
                        reason = "emergency_expired",
                    )
                }
            }

            AnchorState.GEMINI_LIVE_WATCH -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    val nextVerify = finishLiveToVerifyWindow(rt, now, cfg)
                    return AnchorTickOutput(
                        nextRuntime = nextVerify,
                        action = AnchorAction.AUTO_LAUNCH_GEMINI_VERIFY,
                        reason = "live_watch_done_to_verify",
                    )
                }
            }

            AnchorState.FALLBACK_TASK -> {
                if (rt.fallbackFocusEndsElapsedMs > 0L && now >= rt.fallbackFocusEndsElapsedMs) {
                    val nextRt = completeFallbackSuccess(rt, now, cfg)
                    return AnchorTickOutput(
                        nextRuntime = nextRt,
                        action = AnchorAction.NONE,
                        reason = "fallback_focus_completed",
                    )
                }
            }

            AnchorState.EXAM_SESSION -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    val defRt = enterDefenseAudit(rt, now, reason = "exam_time_up_to_defense")
                    return AnchorTickOutput(
                        nextRuntime = defRt,
                        action = AnchorAction.START_DEFENSE_AUDIT,
                        reason = "exam_time_up_to_defense",
                    )
                }
                if (rt.nextExamHeartbeatElapsedMs in 1L..now && input.signals.screenOn && !input.ownUiResumed && !input.calibratorShowing) {
                    val nextHb = now + cfg.examHeartbeatIntervalMin * 60_000L
                    return AnchorTickOutput(
                        nextRuntime = rt.copy(nextExamHeartbeatElapsedMs = nextHb, lastReason = "exam_heartbeat_probe"),
                        action = AnchorAction.SHOW_EXAM_HEARTBEAT,
                        reason = "exam_heartbeat_probe",
                    )
                }
            }

            AnchorState.DEFENSE_AUDIT,
            AnchorState.FREE_WINDOW,
            AnchorState.IDLE_STANDBY -> Unit
        }

        // 3. Companion camera/gallery dwell guard during Gemini windows (>90s reminder)
        if (rt.state == AnchorState.GEMINI_PLAN_PASS || rt.state == AnchorState.GEMINI_VERIFY_PASS) {
            val front = input.signals.frontPackage
            val inMediaCompanion = SafeForegroundPolicy.isGeminiCompanionMediaPkg(front) && !GeminiNodeMatcher.isGeminiPackage(front)
            if (inMediaCompanion && input.signals.screenOn) {
                val entered = if (rt.mediaCompanionEnteredElapsedMs > 0L) rt.mediaCompanionEnteredElapsedMs else now
                rt = rt.copy(mediaCompanionEnteredElapsedMs = entered)
                if (now - entered >= 90_000L && now - rt.lastMediaWarnElapsedMs >= 60_000L) {
                    rt = rt.copy(lastMediaWarnElapsedMs = now)
                    return AnchorTickOutput(
                        nextRuntime = rt,
                        action = AnchorAction.MEDIA_COMPANION_DWELL_WARN,
                        reason = "camera_gallery_dwell_over_90s",
                    )
                }
            } else if (rt.mediaCompanionEnteredElapsedMs != 0L) {
                rt = rt.copy(mediaCompanionEnteredElapsedMs = 0L)
            }
        }

        // 4. GEMINI_LIVE_WATCH signal evaluation
        if (rt.state == AnchorState.GEMINI_LIVE_WATCH) {
            val liveSatisfied = input.signals.satisfiedFor(cfg.liveCheckMode)
            if (liveSatisfied) {
                val accrue = if (input.signals.mutedIdleSuspect) 0 else dt
                return AnchorTickOutput(
                    nextRuntime = rt.copy(
                        connectingUntilElapsedMs = 0L,
                        violationEnteredElapsedMs = 0L,
                        lastLiveOnlineElapsedMs = now,
                        lastReason = if (input.signals.mutedIdleSuspect) "live_online_muted" else "live_online",
                    ),
                    action = AnchorAction.NONE,
                    accrueLiveEffectiveSec = accrue,
                    reason = if (input.signals.mutedIdleSuspect) "live_online_muted" else "live_online",
                )
            }
            if (rt.connectingUntilElapsedMs > now || input.automatorRunning) {
                return AnchorTickOutput(nextRuntime = rt, action = AnchorAction.NONE, reason = "live_connecting")
            }
            if (!input.signals.screenOn) {
                val recallReady = cfg.headsetAcousticRecall &&
                    input.signals.headsetConnected &&
                    rt.lastLiveOnlineElapsedMs > 0L &&
                    (now - rt.lastLiveOnlineElapsedMs) in 15_000L..1_800_000L &&
                    (now - rt.lastHeadsetRecallElapsedMs) >= 45_000L
                if (recallReady) {
                    return AnchorTickOutput(
                        nextRuntime = rt.copy(lastHeadsetRecallElapsedMs = now),
                        action = AnchorAction.HEADSET_ACOUSTIC_RECALL,
                        reason = "headset_dropped_recall",
                    )
                }
                return AnchorTickOutput(nextRuntime = rt, action = AnchorAction.NONE, reason = "live_screen_off")
            }

            val visibleEval = SafeForegroundPolicy.evaluateVisiblePackages(
                visibleAppPackages = input.signals.visibleAppPackages.ifEmpty {
                    listOfNotNull(input.signals.frontPackage.takeIf { it.isNotBlank() })
                },
                state = rt.state,
                config = cfg,
                ownPackage = input.ownPackage,
                ownUiResumed = input.ownUiResumed,
                calibratorShowing = input.calibratorShowing,
            )
            if (!visibleEval.allowed) {
                val vStart = if (rt.violationEnteredElapsedMs > 0L) rt.violationEnteredElapsedMs else now
                if (now - vStart < GEMINI_VIOLATION_DEBOUNCE_MS) {
                    return AnchorTickOutput(
                        nextRuntime = rt.copy(violationEnteredElapsedMs = vStart),
                        action = AnchorAction.NONE,
                        reason = "live_violation_debounce",
                    )
                }
                val pullReady = rt.lastAutoPullElapsedMs <= 0L || (now - rt.lastAutoPullElapsedMs) >= 20_000L
                return AnchorTickOutput(
                    nextRuntime = if (pullReady) rt.copy(lastAutoPullElapsedMs = now, violationEnteredElapsedMs = 0L) else rt,
                    action = if (pullReady) AnchorAction.PULL_LIVE else AnchorAction.SHOW_LOCK_OR_SILENCE,
                    blockedPackage = visibleEval.blockedPackage,
                    recordIntercept = true,
                    reason = visibleEval.reason,
                )
            } else if (rt.violationEnteredElapsedMs != 0L) {
                rt = rt.copy(violationEnteredElapsedMs = 0L)
            }

            if (input.signals.inGeminiPkg) {
                val reconnectReady = rt.lastAutoPullElapsedMs <= 0L || (now - rt.lastAutoPullElapsedMs) >= 20_000L
                return AnchorTickOutput(
                    nextRuntime = if (reconnectReady) rt.copy(lastAutoPullElapsedMs = now) else rt,
                    action = if (reconnectReady) AnchorAction.RECONNECT_LIVE_DIRECT else AnchorAction.NONE,
                    reason = "live_in_gemini_awaiting_reconnect",
                )
            }
            return AnchorTickOutput(nextRuntime = rt, action = AnchorAction.NONE, reason = "live_watch_standby")
        }

        // 5. Multi-window enforcement (with 1500ms debounce during Gemini windows!)
        val visible = input.signals.visibleAppPackages.ifEmpty {
            listOfNotNull(input.signals.frontPackage.takeIf { it.isNotBlank() })
        }
        val eval = SafeForegroundPolicy.evaluateVisiblePackages(
            visibleAppPackages = visible,
            state = rt.state,
            config = cfg,
            ownPackage = input.ownPackage,
            ownUiResumed = input.ownUiResumed,
            calibratorShowing = input.calibratorShowing,
            activePermitPkg = effectiveActivePermitPkg(rt, now),
            extraAllowedPkgs = rt.examAllowedPkgs,
        )
        if (!eval.allowed && input.signals.screenOn) {
            if (isGeminiWindowState(rt.state)) {
                val vStart = if (rt.violationEnteredElapsedMs > 0L) rt.violationEnteredElapsedMs else now
                if (now - vStart < GEMINI_VIOLATION_DEBOUNCE_MS) {
                    return AnchorTickOutput(
                        nextRuntime = rt.copy(violationEnteredElapsedMs = vStart),
                        action = AnchorAction.NONE,
                        reason = "gemini_transition_debounce",
                    )
                }
                rt = rt.copy(violationEnteredElapsedMs = 0L)
            }

            if (rt.state == AnchorState.IDLE_STANDBY) {
                val cutoff = now - cfg.collisionWindowSec * 1000L
                val recentCollisions = (rt.collisionTimesElapsedMs.filter { it >= cutoff } + now)
                if (recentCollisions.size >= cfg.collisionThreshold) {
                    val silenceRt = enterSilence3m(rt, now, cfg, reason = "collision_${cfg.collisionThreshold}_hits")
                    return AnchorTickOutput(
                        nextRuntime = silenceRt,
                        action = AnchorAction.SHOW_LOCK_OR_SILENCE,
                        blockedPackage = eval.blockedPackage,
                        recordSilenceFlip = true,
                        recordIntercept = true,
                        reason = silenceRt.lastReason,
                    )
                }
                rt = rt.copy(collisionTimesElapsedMs = recentCollisions, lastReason = eval.reason)
            }
            return AnchorTickOutput(
                nextRuntime = rt,
                action = AnchorAction.SHOW_LOCK_OR_SILENCE,
                blockedPackage = eval.blockedPackage,
                recordIntercept = true,
                reason = eval.reason,
            )
        } else if (rt.violationEnteredElapsedMs != 0L) {
            rt = rt.copy(violationEnteredElapsedMs = 0L)
        }

        // 6. Unlocked & focus proactive micro-submit popup trigger (35–75m daytime random cadence)
        val canProactive = cfg.proactivePopupEnabled &&
            input.signals.screenOn &&
            !input.ownUiResumed &&
            !input.calibratorShowing &&
            !FreeWindowPolicy.isInNightHardLock(input.minuteOfDay, cfg) &&
            (rt.state == AnchorState.IDLE_STANDBY || rt.state == AnchorState.FOCUS_BLOCK || rt.state == AnchorState.FREE_WINDOW) &&
            rt.nextProactivePopupElapsedMs in 1L..now &&
            effectiveActivePermitPkg(rt, now).isEmpty()
        if (canProactive) {
            val nextAt = ProactivePopupDeck.computeNextProactivePopupElapsedMs(now, cfg)
            return AnchorTickOutput(
                nextRuntime = rt.copy(nextProactivePopupElapsedMs = nextAt, lastReason = "proactive_popup_trigger"),
                action = AnchorAction.SHOW_PROACTIVE_POPUP,
                reason = "proactive_popup_trigger",
            )
        }

        return AnchorTickOutput(
            nextRuntime = rt,
            action = AnchorAction.NONE,
            reason = eval.reason,
        )
    }
}
