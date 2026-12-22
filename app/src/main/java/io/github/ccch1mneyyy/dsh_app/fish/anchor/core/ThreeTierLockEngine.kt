package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.ceil

/**
 * Single Source of Truth for Workday / Weekend / Busy / Idle / Curfew-Exempt state.
 * Eliminates the previous 4-way split across YumaoPrefs, NightCurfew, UsageModels, and AnchorA11yService.
 */
data class DayModeSnapshot(
    val isoDayOfWeek: Int, // 1=Mon .. 7=Sun
    val minuteOfDay: Int, val isWeekend: Boolean, val isBusyWindow: Boolean, val isNightCurfewWindow: Boolean,
    val isCurfewExemptNight: Boolean, val overrideActive: Boolean, val modeLabel: String, val windowLabel: String,
) {
    val isWorkday: Boolean get() = !isWeekend
    val isRedeemBusyRate: Boolean get() = !isWeekend && isBusyWindow

    fun toMap(): Map<String, Any?> = mapOf(
        "isoDayOfWeek" to isoDayOfWeek, "minuteOfDay" to minuteOfDay, "isWeekend" to isWeekend, "isWorkday" to isWorkday,
        "isBusyWindow" to isBusyWindow, "isNightCurfewWindow" to isNightCurfewWindow,
        "isCurfewExemptNight" to isCurfewExemptNight, "overrideActive" to overrideActive, "modeLabel" to modeLabel,
        "windowLabel" to windowLabel, "isRedeemBusyRate" to isRedeemBusyRate,
    )
}

object DayModeTruthEngine {
    private val SHANGHAI_TZ: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    fun calendarDowToIso(calDow: Int): Int = when (calDow) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    fun resolve(policy: RuntimePolicyConfig, nowMs: Long = System.currentTimeMillis()): DayModeSnapshot {
        val cal = Calendar.getInstance(SHANGHAI_TZ).apply { timeInMillis = nowMs }
        val isoDow = calendarDowToIso(cal.get(Calendar.DAY_OF_WEEK))
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val cfg = policy.dayModeTruth

        val overrideValid = cfg.mode != DayModeOverride.AUTO_CALENDAR &&
            (cfg.overrideUntilMs <= 0L || nowMs < cfg.overrideUntilMs)
        val isWeekend = when {
            overrideValid && cfg.mode == DayModeOverride.FORCE_WEEKEND -> true
            overrideValid && cfg.mode == DayModeOverride.FORCE_WORKDAY -> false
            else -> isoDow in cfg.weekendIsoDays
        }

        val matchedBusy = if (!isWeekend) cfg.busyWindows.firstOrNull { it.contains(minuteOfDay) } else null
        val isBusy = matchedBusy != null

        val inNightClock = minuteOfDay >= cfg.hardCurfewStartMin || minuteOfDay < cfg.wakeEndMin
        val prevIsoDow = if (isoDow == 1) 7 else isoDow - 1
        val nightStartIsoDow = if (minuteOfDay < cfg.wakeEndMin) prevIsoDow else isoDow
        val isCurfewExempt = nightStartIsoDow in cfg.curfewExemptNightIsoDays

        val modeLabel = when {
            overrideValid && cfg.mode == DayModeOverride.FORCE_WEEKEND -> "周末模式(手动)"
            overrideValid && cfg.mode == DayModeOverride.FORCE_WORKDAY -> "工作日模式(手动)"
            isWeekend -> "周末模式"
            else -> "工作日模式"
        }
        val windowLabel = when {
            inNightClock && !isCurfewExempt -> "深夜护眠锁"
            isWeekend -> "周末闲时倍率"
            isBusy -> matchedBusy.label
            else -> "日间闲时"
        }
        return DayModeSnapshot(
            isoDayOfWeek = isoDow, minuteOfDay = minuteOfDay, isWeekend = isWeekend, isBusyWindow = isBusy,
            isNightCurfewWindow = inNightClock && !isCurfewExempt, isCurfewExemptNight = isCurfewExempt, overrideActive = overrideValid,
            modeLabel = modeLabel, windowLabel = windowLabel,
        )
    }
}

/**
 * Three-Tier Lock Engine (Absolute Whitelist / Buffer Timed Tier / Entertainment Blacklist)
 * wired directly to REAL `UsageStats` + `A11yUsageStopwatch` cumulative seconds and 10m hop tracking.
 */
enum class LockTier(val code: String, val label: String) {
    ABSOLUTE_WHITELIST("whitelist", "绝对白名单"),
    UTILITY_GENTLE("utility", "办事通讯档"),
    BUFFER_TIMED("buffer", "滑坡灰区档"),
    ENTERTAINMENT_BLACKLIST("entertainment", "娱乐黑名单"),
}

enum class ThreeTierDecisionKind {
    ALLOW,
    ALLOW_PASS_ACTIVE,
    ALLOW_UTILITY_GENTLE,
    PROMPT_BUFFER_PASS,
    HARD_BLOCK_BLACKLIST,
    HARD_BLOCK_CAP_EXCEEDED,
    HARD_BLOCK_HOP_BYPASS,
    HARD_BLOCK_COOLDOWN,
    HARD_BLOCK_DIARY_PENDING,
}

data class ThreeTierLockInput(
    val frontPackage: String, val ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE, val ownUiResumed: Boolean = false,
    val cameraHardwareInUse: Boolean = false, val isImeOrSystemEssential: Boolean = false, val isHomeLauncher: Boolean = false,
    val isStudyOrExtraSafe: Boolean = false, val isUtilityGentle: Boolean = false, val isBufferUtility: Boolean = false,
    val isEntertainmentBlacklist: Boolean = false, val isUnclassifiedThirdParty: Boolean = false,
    val isHighDopaminePkg: Boolean = false, val highDopamineTodaySec: Int = 0, val diaryCheckinBlocked: Boolean = false,
    val dayMode: DayModeSnapshot, val policy: RuntimePolicyConfig,
    /** Real cumulative foreground seconds today for `frontPackage` (max of UsageStats & A11yStopwatch). */
    val pkgUsedTodaySec: Int = 0,
    /** Real cumulative entertainment seconds today across ALL entertainment blacklist apps. */
    val entTotalTodaySec: Int = 0,
    /** Real foreground seconds accumulated in blacklisted apps over the rolling 10-minute window (anti hop-bypass). */
    val rolling10mEntHopSec: Int = 0, val activePassPkg: String = "", val activePassUntilMs: Long = 0L,
    val bufferPassesUsedToday: Int = 0, val sameAppLastPassEndMs: Long = 0L, val globalRedeemCooldownUntilMs: Long = 0L,
    val isRestOrPaused: Boolean = false, val dailyGoalReached: Boolean = false, val nowMs: Long = System.currentTimeMillis(),
)

data class ThreeTierLockDecision(
    val kind: ThreeTierDecisionKind, val tier: LockTier, val reason: String, val shouldKickHome: Boolean = false,
    val bypassCircuitBreaker: Boolean = false, val remainingCapSec: Int = 0, val suggestedPassMin: Int = 5,
)

object ThreeTierLockEngine {

    fun classify(input: ThreeTierLockInput): LockTier = when {
        input.ownUiResumed ||
            input.cameraHardwareInUse ||
            input.frontPackage == input.ownPackage ||
            input.isImeOrSystemEssential ||
            input.isStudyOrExtraSafe ||
            input.isHomeLauncher -> LockTier.ABSOLUTE_WHITELIST
        input.isEntertainmentBlacklist -> LockTier.ENTERTAINMENT_BLACKLIST
        input.isBufferUtility -> LockTier.BUFFER_TIMED
        input.isUtilityGentle -> LockTier.UTILITY_GENTLE
        else -> if (input.policy.defaultStrictClassify) LockTier.BUFFER_TIMED else LockTier.UTILITY_GENTLE
    }

    fun evaluate(input: ThreeTierLockInput): ThreeTierLockDecision {
        if (input.isRestOrPaused) {
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.ALLOW, tier = LockTier.ABSOLUTE_WHITELIST, reason = "休息日/暂停状态放行",
            )
        }
        val tier = classify(input)
        val cfg = input.policy.threeTier.normalized()

        // Tier 0: Absolute Whitelist (System, Camera U0.1, IME, Study Tools, Own UI) — NEVER block
        if (tier == LockTier.ABSOLUTE_WHITELIST) {
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.ALLOW, tier = LockTier.ABSOLUTE_WHITELIST,
                reason = if (input.cameraHardwareInUse) "摄像头/扫码硬件运行中，最高优先级免疫放行" else "绝对白名单/系统与学习工具放行",
            )
        }

        if (tier == LockTier.UTILITY_GENTLE) {
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.ALLOW_UTILITY_GENTLE, tier = LockTier.UTILITY_GENTLE, reason = "办事/通讯/浏览器放行（连续停留 ≥15m 仅轻提醒）",
            )
        }

        val hasActivePass = input.activePassPkg == input.frontPackage && input.nowMs < input.activePassUntilMs
        val dailyCapSec = (if (input.dayMode.isWeekend) cfg.weekendEntDailyHardCapMin else cfg.workdayEntDailyHardCapMin) * 60
        val winCapMin = MasterSchedulerEngine.windowCumulativeCapMin(input.dayMode, input.dayMode.minuteOfDay, input.dailyGoalReached, cfg)
        val effectiveCapSec = minOf(dailyCapSec, winCapMin * 60)
        val sharedRemain = (effectiveCapSec - input.entTotalTodaySec).coerceAtLeast(0)

        // High-dopamine short-video sub-pool cap (e.g. Douyin/Kuaishou/XHS <= 90m/day inside 180-240m total reservoir)
        if (input.isHighDopaminePkg && input.highDopamineTodaySec >= cfg.highDopamineDailyCapMin * 60) {
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.HARD_BLOCK_CAP_EXCEEDED, tier = tier,
                reason = "高毒短视频子池今日已满 ${cfg.highDopamineDailyCapMin}m（实计 ${input.highDopamineTodaySec / 60}m），剩余总额请留给长视频/慢娱乐",
                shouldKickHome = true, bypassCircuitBreaker = true, remainingCapSec = 0,
            )
        }

        // Tier 2: Entertainment Blacklist — real UsageStats cumulative hard cap + window cap + hop-bypass defense + 22:00 diary gate
        if (tier == LockTier.ENTERTAINMENT_BLACKLIST) {
            if (input.diaryCheckinBlocked && !hasActivePass) {
                return ThreeTierLockDecision(
                    kind = ThreeTierDecisionKind.HARD_BLOCK_DIARY_PENDING, tier = LockTier.ENTERTAINMENT_BLACKLIST,
                    reason = "22:00 今朝独立图文日记尚未完成，先拍新图写 ≥15 字再娱乐", shouldKickHome = true, bypassCircuitBreaker = true, remainingCapSec = 0,
                )
            }
            if (input.entTotalTodaySec >= effectiveCapSec) {
                val capHint = if (winCapMin * 60 < dailyCapSec) "本时段分仓上限 ${winCapMin}m（下个时段解封）" else "${input.dayMode.modeLabel}硬上限 ${dailyCapSec / 60}m"
                return ThreeTierLockDecision(
                    kind = ThreeTierDecisionKind.HARD_BLOCK_CAP_EXCEEDED, tier = LockTier.ENTERTAINMENT_BLACKLIST,
                    reason = "今日娱乐累计 ${input.entTotalTodaySec / 60}m 已达$capHint，强制收回",
                    shouldKickHome = true, bypassCircuitBreaker = true, remainingCapSec = 0,
                )
            }
            if (hasActivePass) {
                return ThreeTierLockDecision(
                    kind = ThreeTierDecisionKind.ALLOW_PASS_ACTIVE, tier = LockTier.ENTERTAINMENT_BLACKLIST,
                    reason = "单 App 兑换通行证生效中（剩 ${((input.activePassUntilMs - input.nowMs) / 1000L).coerceAtLeast(1)}s）",
                    bypassCircuitBreaker = true, remainingCapSec = sharedRemain,
                )
            }
            if (input.rolling10mEntHopSec >= cfg.rolling10mEntHopCapSec) {
                return ThreeTierLockDecision(
                    kind = ThreeTierDecisionKind.HARD_BLOCK_HOP_BYPASS, tier = LockTier.ENTERTAINMENT_BLACKLIST,
                    reason = "检测到近 10 分钟内碎切娱乐累计 ${input.rolling10mEntHopSec}s（阈值 ${cfg.rolling10mEntHopCapSec}s），已封堵绕过",
                    shouldKickHome = true, bypassCircuitBreaker = true, remainingCapSec = sharedRemain,
                )
            }
            if (input.nowMs < input.globalRedeemCooldownUntilMs) {
                val cdMin = ((input.globalRedeemCooldownUntilMs - input.nowMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                return ThreeTierLockDecision(
                    kind = ThreeTierDecisionKind.HARD_BLOCK_COOLDOWN, tier = LockTier.ENTERTAINMENT_BLACKLIST,
                    reason = "全局兑换停滞期生效中（剩 ${cdMin}m），防止连续叠兑绕过",
                    shouldKickHome = true, bypassCircuitBreaker = true, remainingCapSec = sharedRemain,
                )
            }
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.HARD_BLOCK_BLACKLIST, tier = LockTier.ENTERTAINMENT_BLACKLIST,
                reason = "娱乐黑名单受控（今日 ${input.entTotalTodaySec / 60}m · 本时段剩 ${sharedRemain / 60}m）：可用积分按${input.dayMode.windowLabel}倍率兑换",
                shouldKickHome = true, bypassCircuitBreaker = true, remainingCapSec = sharedRemain,
            )
        }

        // Tier 1: Buffer Timed Tier — 1 free emergency pass, then shares 180/240m total reservoir & window cap
        val bufferDailyCapSec = cfg.bufferDailyCapMin * 60
        if (input.entTotalTodaySec >= effectiveCapSec) {
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.HARD_BLOCK_CAP_EXCEEDED, tier = LockTier.BUFFER_TIMED,
                reason = "今日娱乐与灰区共享分仓已满 ${winCapMin}m（实计 ${input.entTotalTodaySec / 60}m），下个时段解封",
                shouldKickHome = true, remainingCapSec = 0,
            )
        }
        if (hasActivePass) {
            if (input.pkgUsedTodaySec >= bufferDailyCapSec) {
                return ThreeTierLockDecision(
                    kind = ThreeTierDecisionKind.HARD_BLOCK_CAP_EXCEEDED, tier = LockTier.BUFFER_TIMED,
                    reason = "该缓冲应用今日累计 ${input.pkgUsedTodaySec / 60}m 已达上限 ${cfg.bufferDailyCapMin}m，强制拉回",
                    shouldKickHome = true, remainingCapSec = 0,
                )
            }
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.ALLOW_PASS_ACTIVE, tier = LockTier.BUFFER_TIMED, reason = "缓冲限时放行生效中",
                remainingCapSec = sharedRemain,
            )
        }
        if (input.pkgUsedTodaySec >= bufferDailyCapSec) {
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.HARD_BLOCK_CAP_EXCEEDED, tier = LockTier.BUFFER_TIMED,
                reason = "缓冲档今日已满 ${cfg.bufferDailyCapMin}m 上限（实际 ${input.pkgUsedTodaySec / 60}m）",
                shouldKickHome = true, remainingCapSec = 0,
            )
        }
        val cooldownMs = cfg.bufferSameAppCooldownMin * 60_000L
        if (input.sameAppLastPassEndMs > 0L && (input.nowMs - input.sameAppLastPassEndMs) in 0L until cooldownMs) {
            val rem = ((cooldownMs - (input.nowMs - input.sameAppLastPassEndMs) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.HARD_BLOCK_COOLDOWN, tier = LockTier.BUFFER_TIMED,
                reason = "缓冲冷却中（剩 ${rem}m 再可申请）",
                shouldKickHome = true, remainingCapSec = sharedRemain,
            )
        }
        if (input.bufferPassesUsedToday >= cfg.bufferDailyMaxPasses) {
            return ThreeTierLockDecision(
                kind = ThreeTierDecisionKind.HARD_BLOCK_BLACKLIST, tier = LockTier.BUFFER_TIMED,
                reason = "今日 ${cfg.bufferDailyMaxPasses} 次免费应急已用，可花积分共享大水库兑换（本时段剩 ${sharedRemain / 60}m）",
                shouldKickHome = true, remainingCapSec = sharedRemain,
            )
        }
        return ThreeTierLockDecision(
            kind = ThreeTierDecisionKind.PROMPT_BUFFER_PASS, tier = LockTier.BUFFER_TIMED,
            reason = "限额缓冲档：可领 ${cfg.bufferSinglePassMin}m 免费应急（剩 ${cfg.bufferDailyMaxPasses - input.bufferPassesUsedToday} 次），或积分共享兑（本时段剩 ${sharedRemain / 60}m）",
            remainingCapSec = sharedRemain, suggestedPassMin = cfg.bufferSinglePassMin,
        )
    }
}

/**
 * Busy/Idle Dynamic Reward Redemption Engine with global anti-stacking cooldown.
 */
data class RedemptionQuote(
    val allowed: Boolean, val grantedPassMin: Int, val bankCostMin: Int, val costMultiplier: Double, val cooldownAfterMin: Int,
    val rateLabel: String, val rejectReason: String = "",
)

object RewardRedemptionEngine {
    fun quote(
        requestedPassMin: Int,
        currentBankMin: Int,
        dayMode: DayModeSnapshot,
        policy: RuntimePolicyConfig,
        entTotalTodaySec: Int,
        globalRedeemCooldownUntilMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        diaryRequiredPending: Boolean = false,
        dailyQuotaMet: Boolean = false,
        isHighDopaminePkg: Boolean = false,
        highDopamineTodaySec: Int = 0,
    ): RedemptionQuote {
        val rCfg = policy.redemption.normalized()
        val gCfg = policy.threeTier.normalized()
        val isRelaxed = dayMode.isWeekend || !dayMode.isBusyWindow || (rCfg.daytimeIdleAutoRelaxEnabled && dailyQuotaMet)
        val isBusy = !isRelaxed
        val mult = if (isRelaxed) rCfg.idleCostMultiplier else rCfg.busyCostMultiplier
        val baseMax = when {
            dayMode.isWeekend -> rCfg.weekendSinglePassMaxMin
            isRelaxed -> rCfg.idleSinglePassMaxMin
            else -> rCfg.busySinglePassMaxMin
        }
        val singleMax = if (isHighDopaminePkg) minOf(baseMax, 15) else baseMax
        val cooldownMin = if (isRelaxed) rCfg.idleGlobalCooldownMin else rCfg.busyGlobalCooldownMin
        val rateLabel = when {
            dayMode.isWeekend -> "周末放松 ${fmtRatio(mult)}:1（单次≤${singleMax}m · 冷却${cooldownMin}m）"
            isBusy -> "学习时段 ${fmtRatio(mult)}:1（单次≤${singleMax}m · 冷却${cooldownMin}m）"
            dailyQuotaMet -> "达标放松 ${fmtRatio(mult)}:1（单次≤${singleMax}m · 冷却${cooldownMin}m）"
            else -> "放松时段 ${fmtRatio(mult)}:1（单次≤${singleMax}m · 冷却${cooldownMin}m）"
        }

        if (diaryRequiredPending) {
            return RedemptionQuote(
                allowed = false, grantedPassMin = 0, bankCostMin = 0, costMultiplier = mult, cooldownAfterMin = cooldownMin,
                rateLabel = rateLabel, rejectReason = "先完成 22:00 今朝独立图文日记打卡再兑换娱乐",
            )
        }

        if (rCfg.antiStackingEnabled && nowMs < globalRedeemCooldownUntilMs) {
            val rem = ((globalRedeemCooldownUntilMs - nowMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return RedemptionQuote(
                allowed = false, grantedPassMin = 0, bankCostMin = 0, costMultiplier = mult, cooldownAfterMin = cooldownMin,
                rateLabel = rateLabel,
                rejectReason = "防连兑停滞期内：还需等待 ${rem} 分钟才能再次兑换任何娱乐/缓冲放行",
            )
        }

        val dailyCapSec = (if (dayMode.isWeekend) gCfg.weekendEntDailyHardCapMin else gCfg.workdayEntDailyHardCapMin) * 60
        val remainCapMin = ((dailyCapSec - entTotalTodaySec) / 60).coerceAtLeast(0)
        if (remainCapMin <= 0) {
            return RedemptionQuote(
                allowed = false, grantedPassMin = 0, bankCostMin = 0, costMultiplier = mult,
                cooldownAfterMin = cooldownMin, rateLabel = rateLabel,
                rejectReason = "今日娱乐累计已达上限（${dailyCapSec / 60}m），明日再兑换",
            )
        }
        val windowCapMin = MasterSchedulerEngine.windowCumulativeCapMin(dayMode, dayMode.minuteOfDay, dailyQuotaMet, gCfg)
        val windowRemainMin = ((windowCapMin * 60 - entTotalTodaySec) / 60).coerceAtLeast(0)
        if (windowRemainMin <= 0) {
            return RedemptionQuote(
                allowed = false, grantedPassMin = 0, bankCostMin = 0, costMultiplier = mult,
                cooldownAfterMin = cooldownMin, rateLabel = rateLabel,
                rejectReason = "当前时段分仓限额（${windowCapMin}m）已用完，下个时段自动解封",
            )
        }
        val hdRemainMin = if (isHighDopaminePkg) ((gCfg.highDopamineDailyCapMin * 60 - highDopamineTodaySec) / 60).coerceAtLeast(0) else Int.MAX_VALUE
        if (isHighDopaminePkg && hdRemainMin <= 0) {
            return RedemptionQuote(
                allowed = false, grantedPassMin = 0, bankCostMin = 0, costMultiplier = mult,
                cooldownAfterMin = cooldownMin, rateLabel = rateLabel,
                rejectReason = "高毒短视频子池已达今日 ${gCfg.highDopamineDailyCapMin}m 上限，请改用长视频/慢娱乐",
            )
        }
        val granted = requestedPassMin.coerceIn(1, minOf(singleMax, remainCapMin, windowRemainMin, hdRemainMin))
        val cost = ceil(granted * mult).toInt().coerceAtLeast(1)
        if (currentBankMin < cost) {
            return RedemptionQuote(
                allowed = false, grantedPassMin = granted, bankCostMin = cost, costMultiplier = mult, cooldownAfterMin = cooldownMin,
                rateLabel = rateLabel,
                rejectReason = "时间银行不足：当前 ${currentBankMin}m，按$rateLabel 需 ${cost}m（先完成 1 块专注或验收再兑）",
            )
        }

        return RedemptionQuote(
            allowed = true, grantedPassMin = granted, bankCostMin = cost, costMultiplier = mult, cooldownAfterMin = cooldownMin,
            rateLabel = rateLabel,
        )
    }

    private fun fmtRatio(r: Double): String =
        if (r % 1.0 == 0.0) r.toInt().toString() else String.format("%.1f", r)
}
