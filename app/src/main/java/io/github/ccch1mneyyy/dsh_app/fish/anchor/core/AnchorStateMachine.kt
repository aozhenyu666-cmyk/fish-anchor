package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class AnchorState(val label: String) {
    DEFAULT_LOCK("底网变砖锁"),
    SILENCE_3M("强制静默清脑"),
    FLIP_CHOICE("清脑完成 · 选出口"),
    GEMINI_TEXT_PASS("Gemini 文字/交图窗"),
    GEMINI_LIVE_WATCH("Gemini Live 实时盯梢"),
    FALLBACK_TASK("固定保底任务"),
    REWARD_PASS("验收放行通行证"),
    EMERGENCY_3M("15秒应急临时放行"),
}

enum class AnchorAction {
    NONE,
    SHOW_LOCK_OR_SILENCE,
    PULL_LIVE,
    RECONNECT_LIVE_DIRECT,
    HEADSET_ACOUSTIC_RECALL,
    MEDIA_COMPANION_DWELL_WARN,
}

data class AnchorRuntimeState(
    val state: AnchorState = AnchorState.DEFAULT_LOCK,
    val stateEndsElapsedMs: Long = 0L,
    val geminiCooldownUntilElapsedMs: Long = 0L,
    val consecutiveEmptyHanded: Int = 0,
    val collisionTimesElapsedMs: List<Long> = emptyList(),
    val connectingUntilElapsedMs: Long = 0L,
    val lastLiveOnlineElapsedMs: Long = 0L,
    val lastAutoPullElapsedMs: Long = 0L,
    val lastHeadsetRecallElapsedMs: Long = 0L,
    val mediaCompanionEnteredElapsedMs: Long = 0L,
    val lastMediaWarnElapsedMs: Long = 0L,
    val lastTriggeredScheduleKey: String = "",
    val nextRandomPulseElapsedMs: Long = 0L,
    val fallbackSolvedCount: Int = 0,
    val fallbackFocusEndsElapsedMs: Long = 0L,
    val lastReason: String = "init",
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
 * Pure JVM-testable single 8-state monotonic state machine for 「语锚·静默」.
 */
object AnchorStateMachine {
    fun isGeminiInCooldown(runtime: AnchorRuntimeState, nowElapsedMs: Long): Boolean =
        runtime.geminiCooldownUntilElapsedMs > nowElapsedMs

    fun geminiCooldownRemainingSec(runtime: AnchorRuntimeState, nowElapsedMs: Long): Int =
        ((runtime.geminiCooldownUntilElapsedMs - nowElapsedMs).coerceAtLeast(0L) / 1000L).toInt()

    fun stateRemainingSec(runtime: AnchorRuntimeState, nowElapsedMs: Long): Int =
        ((runtime.stateEndsElapsedMs - nowElapsedMs).coerceAtLeast(0L) / 1000L).toInt()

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
            collisionTimesElapsedMs = emptyList(),
            connectingUntilElapsedMs = 0L,
            mediaCompanionEnteredElapsedMs = 0L,
            nextRandomPulseElapsedMs = nextPulse,
            lastReason = reason,
        )
    }

    fun enterGeminiTextPass(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        durationMin: Int,
        reason: String = "gemini_text_pass",
    ): AnchorRuntimeState = runtime.copy(
        state = AnchorState.GEMINI_TEXT_PASS,
        stateEndsElapsedMs = nowElapsedMs + durationMin.coerceIn(1, 30) * 60_000L,
        connectingUntilElapsedMs = nowElapsedMs + 15_000L,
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
        connectingUntilElapsedMs = nowElapsedMs + config.normalized().connectingWindowSec * 1000L,
        lastAutoPullElapsedMs = nowElapsedMs,
        mediaCompanionEnteredElapsedMs = 0L,
        lastReason = reason,
    )

    fun enterFallbackTask(runtime: AnchorRuntimeState, nowElapsedMs: Long, config: AnchorConfig): AnchorRuntimeState =
        runtime.copy(
            state = AnchorState.FALLBACK_TASK,
            stateEndsElapsedMs = 0L,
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
        val nextState = if (rewardMin > 0) AnchorState.REWARD_PASS else AnchorState.DEFAULT_LOCK
        val endsAt = if (rewardMin > 0) nowElapsedMs + rewardMin * 60_000L else 0L
        return runtime.copy(
            state = nextState,
            stateEndsElapsedMs = endsAt,
            consecutiveEmptyHanded = 0,
            geminiCooldownUntilElapsedMs = 0L,
            connectingUntilElapsedMs = 0L,
            mediaCompanionEnteredElapsedMs = 0L,
            lastReason = reason,
        )
    }

    fun enterEmergency3m(runtime: AnchorRuntimeState, nowElapsedMs: Long, config: AnchorConfig): AnchorRuntimeState =
        runtime.copy(
            state = AnchorState.EMERGENCY_3M,
            stateEndsElapsedMs = nowElapsedMs + config.normalized().emergencyDurationMin * 60_000L,
            connectingUntilElapsedMs = 0L,
            lastReason = "emergency_15s_valve",
        )

    fun finishLiveToHarvestBuffer(
        runtime: AnchorRuntimeState,
        nowElapsedMs: Long,
        config: AnchorConfig,
    ): AnchorRuntimeState = enterGeminiTextPass(
        runtime = runtime,
        nowElapsedMs = nowElapsedMs,
        durationMin = config.normalized().liveHarvestGraceMin,
        reason = "live_ended_harvest_buffer",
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

        // 1. Fixed schedule check (only interrupts DEFAULT_LOCK; never interrupts active Gemini/Fallback/Reward/Emergency)
        if (rt.state == AnchorState.DEFAULT_LOCK) {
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

        // 2. Active state expirations & transitions (pure monotonic elapsedMs)
        when (rt.state) {
            AnchorState.SILENCE_3M -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    rt = rt.copy(state = AnchorState.FLIP_CHOICE, stateEndsElapsedMs = 0L, lastReason = "silence_flipped")
                }
            }

            AnchorState.REWARD_PASS,
            AnchorState.EMERGENCY_3M -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    rt = rt.copy(state = AnchorState.DEFAULT_LOCK, stateEndsElapsedMs = 0L, lastReason = "pass_expired")
                }
            }

            AnchorState.GEMINI_TEXT_PASS -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    val nextEmpty = rt.consecutiveEmptyHanded + 1
                    val hitLimit = nextEmpty >= cfg.emptyHandedLimit
                    val cooldownUntil = if (hitLimit) now + cfg.geminiCooldownMin * 60_000L else rt.geminiCooldownUntilElapsedMs
                    rt = rt.copy(
                        state = AnchorState.DEFAULT_LOCK,
                        stateEndsElapsedMs = 0L,
                        consecutiveEmptyHanded = if (hitLimit) 0 else nextEmpty,
                        geminiCooldownUntilElapsedMs = cooldownUntil,
                        mediaCompanionEnteredElapsedMs = 0L,
                        lastReason = if (hitLimit) "gemini_empty_handed_cooldown" else "gemini_pass_expired_empty",
                    )
                    return AnchorTickOutput(
                        nextRuntime = rt,
                        action = AnchorAction.SHOW_LOCK_OR_SILENCE,
                        recordEmptyHanded = true,
                        reason = rt.lastReason,
                    )
                }
            }

            AnchorState.GEMINI_LIVE_WATCH -> {
                if (rt.stateEndsElapsedMs > 0L && now >= rt.stateEndsElapsedMs) {
                    rt = finishLiveToHarvestBuffer(rt, now, cfg)
                    return AnchorTickOutput(
                        nextRuntime = rt,
                        action = AnchorAction.NONE,
                        reason = "live_watch_to_harvest_buffer",
                    )
                }
            }

            AnchorState.FALLBACK_TASK -> {
                if (rt.fallbackFocusEndsElapsedMs > 0L && now >= rt.fallbackFocusEndsElapsedMs) {
                    rt = completeFallbackSuccess(rt, now, cfg)
                    return AnchorTickOutput(
                        nextRuntime = rt,
                        action = AnchorAction.NONE,
                        reason = "fallback_focus_completed",
                    )
                }
            }

            AnchorState.DEFAULT_LOCK,
            AnchorState.FLIP_CHOICE -> Unit
        }

        // 3. Companion camera/gallery dwell guard during GEMINI_TEXT_PASS (>90s reminder)
        if (rt.state == AnchorState.GEMINI_TEXT_PASS) {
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

        // 4. GEMINI_LIVE_WATCH active signal evaluation
        if (rt.state == AnchorState.GEMINI_LIVE_WATCH) {
            val liveSatisfied = input.signals.satisfiedFor(cfg.liveCheckMode)
            if (liveSatisfied) {
                val accrue = if (input.signals.mutedIdleSuspect) 0 else dt
                return AnchorTickOutput(
                    nextRuntime = rt.copy(
                        connectingUntilElapsedMs = 0L,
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
            // Check multi-window enforcement first during Live Watch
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
                val pullReady = rt.lastAutoPullElapsedMs <= 0L || (now - rt.lastAutoPullElapsedMs) >= 20_000L
                return AnchorTickOutput(
                    nextRuntime = if (pullReady) rt.copy(lastAutoPullElapsedMs = now) else rt,
                    action = if (pullReady) AnchorAction.PULL_LIVE else AnchorAction.SHOW_LOCK_OR_SILENCE,
                    blockedPackage = visibleEval.blockedPackage,
                    recordIntercept = true,
                    reason = visibleEval.reason,
                )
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

        // 5. Multi-window foreground enforcement across all locking/active states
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
        )
        if (!eval.allowed && input.signals.screenOn) {
            if (rt.state == AnchorState.DEFAULT_LOCK) {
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
        }

        return AnchorTickOutput(
            nextRuntime = rt,
            action = AnchorAction.NONE,
            reason = eval.reason,
        )
    }
}
