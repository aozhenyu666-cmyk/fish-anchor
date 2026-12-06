package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class EscalationTier(val level: Int, val label: String) {
    NORMAL(0, "常规巡检"),
    SHORT_PURSUIT(1, "第 1 次逃逸 · 8m 短距追弹"),
    BANK_PENALTY_RESCUE(2, "第 2 次连逃 · 扣 5m 存款 + 破冰模式"),
    SHIZUKU_TIGHTEN_RESCUE(3, "第 3 次及以上连逃 · 扣 10m + 收紧娱乐黑名单"),
}

data class EscapeOutcome(
    val nextStreak: Int,
    val tier: EscalationTier,
    val retryDelayMin: Int,
    val breakBankPenaltyMin: Int,
    val tightenBlacklist: Boolean,
    val activateRescueMode: Boolean,
    val bannerMessage: String,
)

data class SnoozeDecision(
    val allowed: Boolean,
    val delayMin: Int,
    val penaltyMin: Int,
    val requiresReason: Boolean,
    val message: String,
)

/**
 * Pure JVM-testable anti-ghosting, anti-infinite-snooze & awake idle-drift escalation engine.
 */
object AccountabilityEscalator {
    const val FREE_SNOOZE_DAILY_CAP = 2
    const val EXTRA_SNOOZE_PENALTY_MIN = 3
    const val EXTRA_SNOOZE_MIN_REASON_CHARS = 6
    const val IGNORED_POPUP_TIMEOUT_MIN = 12
    const val STRIKE_1_RETRY_MIN = 8
    const val STRIKE_2_RETRY_MIN = 5
    const val STRIKE_2_PENALTY_MIN = 5
    const val STRIKE_3_RETRY_MIN = 5
    const val STRIKE_3_PENALTY_MIN = 10
    const val IDLE_DRIFT_GAP_MIN = 45
    const val IDLE_DRIFT_UNLOCK_THRESHOLD = 4

    private val VAGUE_SNOOZE_RE = Regex("^(有点事|忙着呢|等会|待会|有事|一会再说|正在忙|忙|稍等|等一下)[。！!.]*$")

    fun onPopupEscapedOrIgnored(currentStreak: Int): EscapeOutcome {
        val next = (currentStreak + 1).coerceAtLeast(1).coerceAtMost(10)
        return when (next) {
            1 -> EscapeOutcome(
                nextStreak = next,
                tier = EscalationTier.SHORT_PURSUIT,
                retryDelayMin = STRIKE_1_RETRY_MIN,
                breakBankPenaltyMin = 0,
                tightenBlacklist = false,
                activateRescueMode = false,
                bannerMessage = "上次弹窗未交账，已缩短至 ${STRIKE_1_RETRY_MIN} 分钟后追弹",
            )
            2 -> EscapeOutcome(
                nextStreak = next,
                tier = EscalationTier.BANK_PENALTY_RESCUE,
                retryDelayMin = STRIKE_2_RETRY_MIN,
                breakBankPenaltyMin = STRIKE_2_PENALTY_MIN,
                tightenBlacklist = false,
                activateRescueMode = true,
                bannerMessage = "连续 2 次逃避：已扣 ${STRIKE_2_PENALTY_MIN}m 放风存款，切换至低门槛破冰抢救模式",
            )
            else -> EscapeOutcome(
                nextStreak = next,
                tier = EscalationTier.SHIZUKU_TIGHTEN_RESCUE,
                retryDelayMin = STRIKE_3_RETRY_MIN,
                breakBankPenaltyMin = STRIKE_3_PENALTY_MIN,
                tightenBlacklist = true,
                activateRescueMode = true,
                bannerMessage = "连续 ${next} 次失联：已扣 ${STRIKE_3_PENALTY_MIN}m 存款并收紧纯娱乐黑名单，请用 10 秒破冰重启",
            )
        }
    }

    fun evaluateSnoozeRequest(todaySnoozeCount: Int, rawReason: String): SnoozeDecision {
        val used = todaySnoozeCount.coerceAtLeast(0)
        if (used < FREE_SNOOZE_DAILY_CAP) {
            return SnoozeDecision(
                allowed = true,
                delayMin = 20,
                penaltyMin = 0,
                requiresReason = false,
                message = "已急事延后 20 分钟（今日免费额度已用 ${used + 1}/$FREE_SNOOZE_DAILY_CAP 次）",
            )
        }
        val clean = rawReason.trim()
        if (clean.length < EXTRA_SNOOZE_MIN_REASON_CHARS || VAGUE_SNOOZE_RE.matches(clean)) {
            return SnoozeDecision(
                allowed = false,
                delayMin = 0,
                penaltyMin = 0,
                requiresReason = true,
                message = "今日 $FREE_SNOOZE_DAILY_CAP 次免费延后已用完：请先在输入框写清 ≥${EXTRA_SNOOZE_MIN_REASON_CHARS} 字具体急事（如“帮爸取药排队中”），本次延后将缩至 10m 并扣 ${EXTRA_SNOOZE_PENALTY_MIN}m 存款。",
            )
        }
        return SnoozeDecision(
            allowed = true,
            delayMin = 10,
            penaltyMin = EXTRA_SNOOZE_PENALTY_MIN,
            requiresReason = true,
            message = "已核验急事延后 10 分钟（超额延后扣 ${EXTRA_SNOOZE_PENALTY_MIN}m 存款）",
        )
    }

    fun shouldTriggerIdleDriftNudge(
        nowWallMs: Long,
        lastActiveAnchorWallMs: Long,
        todayCoreMin: Int,
        lastRecordedCoreMin: Int,
        todayUnlocks: Int,
        lastRecordedUnlocks: Int,
    ): Boolean {
        if (lastActiveAnchorWallMs <= 0L || nowWallMs <= lastActiveAnchorWallMs) return false
        val elapsedMin = (nowWallMs - lastActiveAnchorWallMs) / 60_000L
        if (elapsedMin < IDLE_DRIFT_GAP_MIN) return false
        val coreProgressed = todayCoreMin > lastRecordedCoreMin
        val unlockBurst = (todayUnlocks - lastRecordedUnlocks) >= IDLE_DRIFT_UNLOCK_THRESHOLD
        return !coreProgressed && unlockBurst
    }
}
