package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import java.util.UUID

enum class VerdictTier { PASS, CONVERGE, RETRY, CHAT_ONLY, MICRO_SAVED }

data class ConvergentVerdict(
    val tier: VerdictTier, val rule: String = "", val nextStep: String = "", val gap: String = "", val fix5m: String = "",
    val tip: String = "", val bankDeltaMin: Int = 0, val autoEscalatedFromRetry: Boolean = false, val bossQuestion: String = "",
    val isSystemValidationError: Boolean = false,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "tier" to tier.name, "rule" to rule, "nextStep" to nextStep, "gap" to gap, "fix5m" to fix5m, "tip" to tip,
        "bankDeltaMin" to bankDeltaMin, "autoEscalatedFromRetry" to autoEscalatedFromRetry, "bossQuestion" to bossQuestion,
        "isSystemValidationError" to isSystemValidationError,
    )
}

/**
 * v27.2 Strict Boss Verification & Single-Wallet Engine:
 * - FULL_10M + Boss PASS awards +15 pts (10..44m) or +45 pts (>=45m), wallet capped at 120m (100% persistent).
 * - MICRO_3M (MICRO_SAVED), CONVERGE_5M, CHAT_ONLY, RETRY, post-22:30 all award 0 pts.
 * - retry_count hard-locked <= 1; 2nd stall converts to CONVERGE (5m fix) + queues FSRS follow-up for tomorrow.
 */
@Deprecated("Frozen/Retired in v28.2 — replaced by BioCognitiveCoordinator")
object ConvergentVerdictEngine {
    const val PASS_POINTS_STANDARD = 25
    const val PASS_POINTS_DEEP_45M = 90
    const val CONVERGE_5M_REWARD = 10
    const val MICRO_3M_REWARD = 4
    const val MICRO_3M_DAILY_REWARD_CAP = 3
    const val CONVERGE_BANK_BONUS_MIN = 0
    const val DAY_MS = 86_400_000L

    fun passBonusForDuration(durationMin: Int, completedFullTodayBefore: Int = 0): Int {
        val base = when {
            durationMin >= 45 -> 90
            durationMin >= 30 -> 55
            durationMin >= 15 -> 25
            durationMin >= 8 -> 15
            else -> 0
        }
        return if (completedFullTodayBefore >= 1) kotlin.math.ceil(base * 1.25).toInt() else base
    }

    private val VERDICT_RE = Regex(
        """\[YUMAO_VERDICT\|TIER=(PASS|CONVERGE|RETRY|CHAT_ONLY)(?:\|([^\]]+))?\]""",
        RegexOption.IGNORE_CASE,
    )

    fun parseTag(rawText: String): ConvergentVerdict? {
        val m = VERDICT_RE.find(rawText) ?: return null
        val tierStr = m.groupValues[1].uppercase()
        val tail = m.groupValues.getOrNull(2).orEmpty()
        val kv = HashMap<String, String>()
        tail.split('|').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                kv[part.substring(0, idx).trim().uppercase()] = part.substring(idx + 1).trim()
            }
        }
        return when (tierStr) {
            "PASS" -> ConvergentVerdict(
                tier = VerdictTier.PASS,
                rule = kv["RULE"].orEmpty().ifBlank { "已完成本轮物理推进" },
                nextStep = kv["NEXT"].orEmpty(),
                bankDeltaMin = PASS_POINTS_STANDARD,
            )
            "CONVERGE" -> ConvergentVerdict(
                tier = VerdictTier.CONVERGE,
                gap = kv["GAP"].orEmpty().ifBlank { "局部细节仍需单点巩固" },
                fix5m = kv["FIX_5M"].orEmpty().ifBlank { "用 5 分钟补齐刚才卡住的那 1 步" },
                bankDeltaMin = 0,
            )
            "CHAT_ONLY" -> ConvergentVerdict(
                tier = VerdictTier.CHAT_ONLY,
                tip = kv["TIP"].orEmpty().ifBlank { "刚才只是在聊思路，未落到实操" },
                nextStep = kv["NEXT"].orEmpty().ifBlank { "把刚才聊到的第 1 步直接打开软件做 10 分钟" },
                bankDeltaMin = 0,
            )
            else -> ConvergentVerdict(
                tier = VerdictTier.RETRY,
                tip = kv["TIP"].orEmpty().ifBlank { "还缺具体推进痕迹，补 1 句做了哪一步或近 20m 新图" },
                bankDeltaMin = 0,
            )
        }
    }

    private val SYSTEM_ERROR_MARKERS = listOf(
        "离线验收需新鲜截图",
        "去掉标题后至少",
        "冷却墙",
        "请先留 1 句",
        "至少 3 字",
        "未满 3 分钟",
    )

    fun isSystemValidationMessage(text: String): Boolean {
        val clean = text.trim()
        return clean.isNotEmpty() && SYSTEM_ERROR_MARKERS.any { clean.contains(it) }
    }

    /** Hard anti-deadlock invariant: retryCount >= 1 converts RETRY into CONVERGE (NEVER for system format/image errors!). */
    fun reconcile(
        raw: ConvergentVerdict,
        currentRetryCount: Int,
        isFullSlot: Boolean = true,
        isNightNoReward: Boolean = false,
        durationMin: Int = 15,
        completedFullTodayBefore: Int = 0,
        isConverge5m: Boolean = false,
    ): ConvergentVerdict {
        val isSysErr = raw.isSystemValidationError || (raw.tier == VerdictTier.RETRY && isSystemValidationMessage(raw.tip))
        if (isSysErr) {
            return raw.copy(tier = VerdictTier.RETRY, bankDeltaMin = 0, isSystemValidationError = true, autoEscalatedFromRetry = false)
        }
        if (raw.tier == VerdictTier.RETRY && currentRetryCount >= 1) {
            return ConvergentVerdict(
                tier = VerdictTier.CONVERGE,
                gap = raw.tip.ifBlank { "连续两轮卡在同一处，强制转入次日错因追杀表" },
                fix5m = "只用 5 分钟完成最小可检查动作，或开 Live 拆弹", bankDeltaMin = 0, autoEscalatedFromRetry = true,
            )
        }
        val bonus = when {
            raw.tier == VerdictTier.PASS && isFullSlot && !isNightNoReward -> passBonusForDuration(durationMin, completedFullTodayBefore)
            raw.tier == VerdictTier.PASS && isConverge5m && !isNightNoReward -> CONVERGE_5M_REWARD
            else -> 0
        }
        return raw.copy(bankDeltaMin = bonus)
    }

    /**
     * Strict offline fallback: refuses 12-char bluff PASS; requires fresh screenshot OR substantive anchored evidence.
     */
    fun fallbackEvaluate(
        userText: String,
        hasFreshScreenshot: Boolean,
        currentRetryCount: Int,
        targetTitle: String = "",
        durationMin: Int = 15,
    ): ConvergentVerdict {
        val check = Stage2RubricNormalizer.validateOfflineSubstantiveEvidence(targetTitle, userText, hasFreshScreenshot)
        val clean = userText.trim()
        val raw = when {
            !check.ok -> ConvergentVerdict(
                tier = VerdictTier.RETRY, tip = check.reason, isSystemValidationError = true,
            )
            clean.contains("卡") || clean.contains("错") || clean.contains("混") || clean.contains("忘了") ->
                ConvergentVerdict(
                    tier = VerdictTier.CONVERGE,
                    gap = clean.take(60),
                    fix5m = "针对刚才卡住的点做 5 分钟单点修补",
                )
            else -> ConvergentVerdict(
                tier = VerdictTier.PASS,
                rule = clean.take(40).ifBlank { "新鲜截图核验通过" },
            )
        }
        return reconcile(raw, currentRetryCount, isFullSlot = true, durationMin = durationMin)
    }

    /** FSRS lightweight scheduler progressing 1 -> 3 -> 7 -> 14 days. */
    fun nextFsrsSchedule(
        currentIntervalDays: Int,
        currentReps: Int,
        rating: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Triple<Long, Int, Int> {
        val ladder = listOf(1, 3, 7, 14)
        val idx = ladder.indexOfFirst { it >= currentIntervalDays.coerceAtLeast(1) }.let { if (it < 0) 0 else it }
        return when (rating.uppercase()) {
            "FORGOT" -> Triple(nowMs + DAY_MS, 1, 0)
            "HARD" -> {
                val d = ladder[idx]
                Triple(nowMs + d * DAY_MS, d, currentReps + 1)
            }
            "EASY" -> {
                val nextIdx = (idx + 2).coerceAtMost(ladder.lastIndex)
                val d = ladder[nextIdx]
                Triple(nowMs + d * DAY_MS, d, currentReps + 1)
            }
            else -> { // GOOD
                val nextIdx = (idx + 1).coerceAtMost(ladder.lastIndex)
                val d = ladder[nextIdx]
                Triple(nowMs + d * DAY_MS, d, currentReps + 1)
            }
        }
    }

    fun applyMicroSaveToDb(
        context: Context,
        slot: ActiveSlotRow,
        endBookmark: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<Boolean, String> {
        val clean = endBookmark.trim()
        if (clean.length < 3) return false to "请先留 1 句至少 3 字的停手书签"
        val elapsedMin = if (slot.startedMs > 0L) ((nowMs - slot.startedMs) / 60_000L).toInt() else 0
        if (slot.status != "VERIFYING" && elapsedMin < 3) {
            return false to "未满 3 分钟（当前 ${elapsedMin}m），再坚持一下留书签存盘"
        }
        val db = NextDb.get(context)
        if (!slot.matterId.isNullOrBlank()) {
            db.touchMatterProgress(slot.matterId, nextStepOverride = clean, addSlot = 0, nowMs = nowMs)
            db.resetMatterFailStreak(slot.matterId, nowMs)
        }
        val realMin = maxOf(3, elapsedMin).coerceIn(3, 60)
        db.insertFragmentIgnoreDup(
            FragmentRow(
                id = "sr_${UUID.randomUUID().toString().take(8)}",
                matterId = slot.matterId, source = "slot_receipt",
                summary = "[MICRO_3M] ${slot.title.ifBlank { "短段" }} · 书签：$clean".take(160),
                rawContent = "DURATION_MIN:$realMin\nBOOKMARK:$clean", isResolved = true, syncState = "LOCAL", createdMs = nowMs,
            ),
        )
        val dayKey = NextDb.todayKey(nowMs)
        val dayMode = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(context, nowMs)
        val noReward = DispatchGovernor.isWindDownOrCurfew(dayMode, nowMs)
        val prevCount = NextPrefs.micro3mRewardedToday(context, dayKey)
        val bonus = if (!noReward && prevCount < MICRO_3M_DAILY_REWARD_CAP) {
            NextPrefs.bumpMicro3mRewardedToday(context, dayKey)
            NextPrefs.addBreakBankMin(context, MICRO_3M_REWARD)
            MICRO_3M_REWARD
        } else 0
        NextPrefs.setLastProductiveWorkMs(context, nowMs)
        db.upsertActiveSlot(
            slot.copy(
                tierKind = "MICRO_3M",
                endBookmark = clean.take(120),
                status = "IDLE", verdictTier = "MICRO_SAVED", retryCount = 0, startedMs = 0L, endsMs = 0L,
            ),
        )
        MatterSchedulerEngine.recomputeAllDecay(context, nowMs)
        return true to if (bonus > 0) "3 分钟短段已存盘（+${bonus} 积分 · 今日第 ${prevCount + 1}/$MICRO_3M_DAILY_REWARD_CAP 次）"
        else "3 分钟短段已存盘（记实绩，今日头 3 次已领）"
    }

    fun applyToDb(
        context: Context,
        slot: ActiveSlotRow,
        verdict: ConvergentVerdict,
        endBookmark: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        val db = NextDb.get(context)
        val dayKey = NextDb.todayKey(nowMs)
        val isFull = slot.tierKind == "FULL_10M" && slot.slotMode == "MAINLINE_SLICE"
        val isConverge5m = slot.tierKind == "CONVERGE_5M" || slot.slotMode == "FIX_5M"
        val dayMode = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.currentDayMode(context, nowMs)
        val noReward = DispatchGovernor.isWindDownOrCurfew(dayMode, nowMs)
        val completedFullBefore = NextPrefs.completedFullBlocksToday(context, dayKey)
        val effectiveDelta = when {
            verdict.tier == VerdictTier.PASS && isFull && !noReward -> passBonusForDuration(maxOf(slot.durationMin, if (slot.startedMs > 0L) ((nowMs - slot.startedMs) / 60_000L).toInt() else 0), completedFullBefore)
            verdict.tier == VerdictTier.PASS && isConverge5m && !noReward -> CONVERGE_5M_REWARD
            else -> 0
        }
        val newBank = if (effectiveDelta > 0) NextPrefs.addBreakBankMin(context, effectiveDelta) else NextPrefs.breakBankMin(context)
        val nextBookmark = endBookmark.trim().ifBlank { verdict.nextStep }

        val realElapsedMin = if (slot.startedMs > 0L) ((nowMs - slot.startedMs) / 60_000L).toInt().coerceAtLeast(0) else 0
        val recordedMin = when (slot.tierKind) {
            "CONVERGE_5M" -> maxOf(5, realElapsedMin).coerceIn(5, 30)
            "MICRO_3M" -> maxOf(3, realElapsedMin).coerceIn(3, 60)
            else -> maxOf(slot.durationMin, realElapsedMin).coerceIn(10, 120)
        }
        when (verdict.tier) {
            VerdictTier.PASS -> {
                if (!slot.matterId.isNullOrBlank()) {
                    db.touchMatterProgress(
                        id = slot.matterId,
                        nextStepOverride = nextBookmark.ifBlank { null },
                        addSlot = if (isFull) 1 else 0,
                        nowMs = nowMs,
                    )
                    db.resetMatterFailStreak(slot.matterId, nowMs)
                }
                if (verdict.rule.isNotBlank()) {
                    db.insertFragmentIgnoreDup(
                        FragmentRow(
                            id = "ef_${UUID.randomUUID().toString().take(8)}",
                            matterId = slot.matterId, source = "echo_flaw", summary = verdict.rule, rawContent = "PASS 固化口诀",
                            isResolved = true, dueMs = nowMs + 3 * DAY_MS, intervalDays = 3, reps = 1, createdMs = nowMs,
                        ),
                    )
                }
                db.insertFragmentIgnoreDup(
                    FragmentRow(
                        id = "sr_${UUID.randomUUID().toString().take(8)}",
                        matterId = slot.matterId, source = "slot_receipt",
                        summary = "[FULL_10M PASS] ${slot.title.ifBlank { "整块切片" }} · ${nextBookmark.ifBlank { verdict.rule }}".take(160),
                        rawContent = "DURATION_MIN:$recordedMin\nBANK:+${effectiveDelta}m\nRULE:${verdict.rule}\nBOOKMARK:$nextBookmark",
                        isResolved = true, createdMs = nowMs,
                    ),
                )
                NextPrefs.setLastVerifyWallMs(context, nowMs)
                NextPrefs.setLastProductiveWorkMs(context, nowMs)
                if (isFull) {
                    val fullDone = NextPrefs.bumpCompletedFullBlocksToday(context, dayKey)
                    val vit = VitalityAndEnergyEngine.applyEvent(context, "DEEP_SLICE", nowMs)
                    if (VitalityAndEnergyEngine.shouldAutoUnlockL0(fullDone, vit.mentalEnergy)) {
                        VitalityAndEnergyEngine.startL0Recovery(context, nowMs)
                    }
                    if (fullDone % 2 == 0) NextPrefs.setMeditationPendingAfterTwoBlocks(context, true)
                    val doneCnt = NextPrefs.bumpCompletedScreenSlicesToday(context, dayKey)
                    val cfg = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore.load(context)
                    val bCfg = BrickConfig(
                        enabled = cfg.offscreenBrickEnabled, continuousScreenOnMin = cfg.brickScreenOnThresholdMin,
                        brickDurationMin = cfg.brickDurationMin, daytimeQuietSlotEnabled = cfg.daytimeRandomQuietEnabled,
                    )
                    if (OffscreenBrickEngine.shouldTriggerAfterSlice(doneCnt, kotlin.random.Random.nextInt(100), bCfg)) {
                        NextPrefs.setBrickPendingAfterSlice(context, true)
                    }
                }
                db.upsertActiveSlot(
                    slot.copy(
                        endBookmark = nextBookmark.take(120),
                        status = "DONE", verdictTier = "PASS", retryCount = 0, endsMs = 0L,
                    ),
                )
            }
            VerdictTier.CONVERGE -> {
                if (!slot.matterId.isNullOrBlank()) {
                    db.touchMatterProgress(
                        id = slot.matterId,
                        nextStepOverride = verdict.fix5m.ifBlank { nextBookmark.ifBlank { null } },
                        addSlot = 0, nowMs = nowMs,
                    )
                }
                if (verdict.gap.isNotBlank() && !isSystemValidationMessage(verdict.gap)) {
                    db.insertFragmentIgnoreDup(
                        FragmentRow(
                            id = "ef_${UUID.randomUUID().toString().take(8)}",
                            matterId = slot.matterId, source = "echo_flaw", summary = verdict.gap,
                            rawContent = "FIX_5M: ${verdict.fix5m}",
                            isResolved = false, dueMs = nowMs + DAY_MS, intervalDays = 1, reps = 0, createdMs = nowMs,
                        ),
                    )
                }
                db.insertFragmentIgnoreDup(
                    FragmentRow(
                        id = "sr_${UUID.randomUUID().toString().take(8)}",
                        matterId = slot.matterId, source = "slot_receipt",
                        summary = "[CONVERGE_5M] ${slot.title} · 盲区：${verdict.gap}".take(160),
                        rawContent = "DURATION_MIN:$recordedMin\nFIX_5M:${verdict.fix5m}",
                        isResolved = true, createdMs = nowMs,
                    ),
                )
                NextPrefs.setLastVerifyWallMs(context, nowMs)
                NextPrefs.setLastProductiveWorkMs(context, nowMs)
                db.upsertActiveSlot(
                    slot.copy(
                        slotMode = "FIX_5M", tierKind = "CONVERGE_5M",
                        title = verdict.fix5m.ifBlank { "5 分钟单点修补" }.take(60),
                        durationMin = 5,
                        endBookmark = nextBookmark.take(120),
                        status = "IDLE", verdictTier = "CONVERGE", retryCount = 0, startedMs = 0L, endsMs = 0L,
                    ),
                )
            }
            VerdictTier.CHAT_ONLY -> {
                if (!slot.matterId.isNullOrBlank()) {
                    db.touchMatterProgress(slot.matterId, nextStepOverride = nextBookmark.ifBlank { null }, addSlot = 0, nowMs = nowMs)
                }
                db.insertFragmentIgnoreDup(
                    FragmentRow(
                        id = "sr_${UUID.randomUUID().toString().take(8)}",
                        matterId = slot.matterId, source = "slot_receipt",
                        summary = "[CHAT_ONLY] 仅讨论未实操：${nextBookmark.ifBlank { slot.title }}".take(160),
                        rawContent = "DURATION_MIN:0\n${verdict.tip}",
                        isResolved = true, createdMs = nowMs,
                    ),
                )
                db.upsertActiveSlot(
                    slot.copy(
                        status = "IDLE", verdictTier = "CHAT_ONLY", retryCount = 0,
                        endBookmark = nextBookmark.take(120),
                        startedMs = 0L, endsMs = 0L,
                    ),
                )
            }
            VerdictTier.RETRY -> {
                val nextRetry = if (verdict.isSystemValidationError || isSystemValidationMessage(verdict.tip)) {
                    slot.retryCount.coerceIn(0, 1)
                } else {
                    (slot.retryCount + 1).coerceAtMost(1)
                }
                db.upsertActiveSlot(
                    slot.copy(
                        status = "VERIFYING", verdictTier = "RETRY", retryCount = nextRetry,
                    ),
                )
            }
            VerdictTier.MICRO_SAVED -> {
                db.upsertActiveSlot(slot.copy(status = "IDLE", verdictTier = "MICRO_SAVED", retryCount = 0, endsMs = 0L))
            }
        }
        MatterSchedulerEngine.recomputeAllDecay(context, nowMs)
        return newBank
    }
}
