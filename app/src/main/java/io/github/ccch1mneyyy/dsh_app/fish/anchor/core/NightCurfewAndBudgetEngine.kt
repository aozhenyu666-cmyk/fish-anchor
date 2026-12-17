package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V24.0.0 夜间双段收敛、应急暂停/刷题放行预算、与防Gemini逃逸平衡引擎 —— 纯 JVM 无 Android 依赖。
 *
 * 解决四大真实漏洞：
 * 1) 晚上进入「虽不在核心娱乐黑名单、但属于浏览器/刚需/未归类App」反复刷题/连击续命打到凌晨；
 * 2) 白天「1 题暂停 15 分钟」过松且可连续续命；
 * 3) 「严厉模式」白天/深夜自锁或拦截掉学习工具；
 * 4) 深夜把 Gemini 当成无底线发泄/逃避窗口而不睡觉。
 */
enum class NightCurfewStage(val code: String, val label: String) {
    DAYTIME("daytime", "白天推进期"),
    EVENING_WIND_DOWN("wind_down", "晚间收敛期"),
    NIGHT_HARD_CURFEW("hard_curfew", "深夜护眠铁律"),
    ;

    companion object {
        fun fromCode(raw: String?): NightCurfewStage =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: DAYTIME
    }
}

data class NightCurfewPolicy(
    val enabled: Boolean = true,
    val windDownStartMinuteOfDay: Int = 22 * 60 + 30, // 22:30
    val hardLockStartMinuteOfDay: Int = 23 * 60 + 30, // 23:30
    val wakeEndMinuteOfDay: Int = 6 * 60 + 30,        // 06:30
    val lockWeChatInHardCurfew: Boolean = true,
    val lockBrowsersInHardCurfew: Boolean = true,
    val geminiWindDownBudgetMin: Int = 15,
    val geminiHardCurfewGraceMin: Int = 5,
    val exemptFriSatNights: Boolean = true,
) {
    fun normalized(): NightCurfewPolicy {
        val wd = windDownStartMinuteOfDay.coerceIn(20 * 60, 23 * 60 + 45)
        val hl = hardLockStartMinuteOfDay.coerceIn((wd + 15).coerceAtMost(23 * 60 + 59), 23 * 60 + 59)
        val wake = wakeEndMinuteOfDay.coerceIn(5 * 60, 8 * 60 + 30)
        return copy(
            windDownStartMinuteOfDay = wd,
            hardLockStartMinuteOfDay = hl,
            wakeEndMinuteOfDay = wake,
            geminiWindDownBudgetMin = geminiWindDownBudgetMin.coerceIn(5, 30),
            geminiHardCurfewGraceMin = geminiHardCurfewGraceMin.coerceIn(2, 10),
        )
    }

    fun canModifyPolicyNow(hourOfDay: Int, maintenanceWindowActive: Boolean): Boolean {
        if (maintenanceWindowActive) return true
        val h = ((hourOfDay % 24) + 24) % 24
        return h in 7..20
    }

    fun formatMinuteOfDay(minOfDay: Int): String {
        val m = ((minOfDay % (24 * 60)) + (24 * 60)) % (24 * 60)
        return "%02d:%02d".format(m / 60, m % 60)
    }

    companion object {
        fun encode(policy: NightCurfewPolicy): String {
            val p = policy.normalized()
            return AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "enabled" to p.enabled,
                    "windDownStartMinuteOfDay" to p.windDownStartMinuteOfDay,
                    "hardLockStartMinuteOfDay" to p.hardLockStartMinuteOfDay,
                    "wakeEndMinuteOfDay" to p.wakeEndMinuteOfDay,
                    "lockWeChatInHardCurfew" to p.lockWeChatInHardCurfew,
                    "lockBrowsersInHardCurfew" to p.lockBrowsersInHardCurfew,
                    "geminiWindDownBudgetMin" to p.geminiWindDownBudgetMin,
                    "geminiHardCurfewGraceMin" to p.geminiHardCurfewGraceMin,
                    "exemptFriSatNights" to p.exemptFriSatNights,
                ),
            )
        }

        fun decode(json: String?): NightCurfewPolicy {
            if (json.isNullOrBlank()) return NightCurfewPolicy()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return NightCurfewPolicy()
            return NightCurfewPolicy(
                enabled = (m["enabled"] as? Boolean) ?: true,
                windDownStartMinuteOfDay = (m["windDownStartMinuteOfDay"] as? Number)?.toInt() ?: (22 * 60 + 30),
                hardLockStartMinuteOfDay = (m["hardLockStartMinuteOfDay"] as? Number)?.toInt() ?: (23 * 60 + 30),
                wakeEndMinuteOfDay = (m["wakeEndMinuteOfDay"] as? Number)?.toInt() ?: (6 * 60 + 30),
                lockWeChatInHardCurfew = (m["lockWeChatInHardCurfew"] as? Boolean) ?: true,
                lockBrowsersInHardCurfew = (m["lockBrowsersInHardCurfew"] as? Boolean) ?: true,
                geminiWindDownBudgetMin = (m["geminiWindDownBudgetMin"] as? Number)?.toInt() ?: 15,
                geminiHardCurfewGraceMin = (m["geminiHardCurfewGraceMin"] as? Number)?.toInt() ?: 5,
                exemptFriSatNights = (m["exemptFriSatNights"] as? Boolean) ?: true,
            ).normalized()
        }
    }
}

data class TrialPauseVerdict(
    val allowed: Boolean,
    val durationMin: Int,
    val requiredQuizCount: Int,
    val remainingAfter: Int,
    val reason: String,
)

data class Tier2PassVerdict(
    val allowed: Boolean,
    val grantMinutes: Int,
    val midSessionRecheckSec: Int,
    val maxWave2Extensions: Int,
    val remainingFreeToday: Int,
    val reason: String,
)

data class GeminiGovernanceVerdict(
    val entryAllowed: Boolean,
    val triggerAiLandingValve: Boolean,
    val curfewBlocked: Boolean,
    val remainingNightMin: Int,
    val reason: String,
)

data class EmergencyRelaxVerdict(
    val allowed: Boolean,
    val remainingAfter: Int,
    val reason: String,
)

object NightCurfewAndBudgetEngine {
    const val MAX_TRIAL_PAUSES_PER_DAY = 2
    const val TRIAL_PAUSE_COOLDOWN_MS = 60 * 60_000L
    const val TRIAL_PAUSE_DURATION_MIN = 10
    const val TRIAL_PAUSE_QUIZ_COUNT = 2
    const val MAX_EMERGENCY_RELAX_PER_DAY = 2
    const val EMERGENCY_RELAX_COOLDOWN_MS = 45 * 60_000L

    const val MAX_TIER2_FREE_PASSES_PER_DAY = 4
    const val TIER2_SAME_APP_COOLDOWN_MS = 15 * 60_000L
    const val MAX_WIND_DOWN_ERRAND_PASSES = 1
    const val MAX_WAVE2_EXTENSIONS_PER_PASS = 1

    const val DAYTIME_AI_VALVE_THRESHOLD_SEC = 25 * 60
    const val DAYTIME_AI_VALVE_COOLDOWN_MS = 10 * 60_000L

    private val SURVIVAL_CLOCK_PACKAGES = setOf(
        "com.android.deskclock",
        "com.android.BBKClock",
        "com.google.android.deskclock",
    )

    private val SURVIVAL_CAMERA_AND_PAY = setOf(
        "com.eg.android.AlipayGphone",
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator",
        "com.authy.authy",
        "com.beemdevelopment.aegis",
        "org.fedorahosted.freeotp",
        "com.bytedance.android.doubaoime",
        "com.bytedance.ime",
        "com.bytedance.android.ime",
        "com.larus.ime",
        "com.larus.nova",
        "com.sohu.inputmethod.sogou.vivo",
        "com.baidu.input_vivo",
        "com.vivo.inputmethod",
        AppTierGuardEngine.TAILSCALE_PACKAGE,
        "moe.nb4a",
        "io.nekohasekai.sfa",
        "io.nekohasekai.sagernet",
        "com.v2ray.ang",
        "com.github.kr328.clash",
        "com.github.metacubex.clash.meta",
        "com.follow.clash",
        "com.metacubex.clash.meta",
        "com.karing.app",
        "app.hiddify.com",
        "com.getsurfboard.surfboard",
    )

    private val SURVIVAL_CAMERA_PACKAGES = setOf(
        "com.vivo.camera",
        "com.iqoo.camera",
        "com.android.camera",
        "com.android.camera2",
        "com.huawei.camera",
        "com.miui.camera",
        "com.oppo.camera",
    )

    private val SURVIVAL_SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.vivo.permissionmanager",
    )

    /**
     * Only Friday night (Fri windDown .. Sat wakeEnd) and Saturday night (Sat windDown .. Sun wakeEnd)
     * are exempt when `exemptFriSatNights` is true.
     * Sunday night (`SUNDAY >= windDown` .. `MONDAY < wakeEnd`) is strictly enforced.
     */
    fun isWeekendNightExempt(
        dayOfWeek: Int,
        hourOfDay: Int,
        minuteOfHour: Int = 0,
        policy: NightCurfewPolicy = NightCurfewPolicy(),
    ): Boolean {
        val p = policy.normalized()
        if (!p.enabled || !p.exemptFriSatNights) return false
        val totalMin = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
        return when {
            totalMin >= p.windDownStartMinuteOfDay ->
                dayOfWeek == java.util.Calendar.FRIDAY || dayOfWeek == java.util.Calendar.SATURDAY
            totalMin < p.wakeEndMinuteOfDay ->
                dayOfWeek == java.util.Calendar.SATURDAY || dayOfWeek == java.util.Calendar.SUNDAY
            else -> false
        }
    }

    fun resolveStage(
        hourOfDay: Int,
        minuteOfHour: Int = 0,
        policy: NightCurfewPolicy = NightCurfewPolicy(),
        dayOfWeek: Int? = null,
    ): NightCurfewStage {
        val p = policy.normalized()
        if (!p.enabled) return NightCurfewStage.DAYTIME
        if (dayOfWeek != null && isWeekendNightExempt(dayOfWeek, hourOfDay, minuteOfHour, p)) {
            return NightCurfewStage.DAYTIME
        }
        val totalMin = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
        return when {
            totalMin >= p.hardLockStartMinuteOfDay || totalMin < p.wakeEndMinuteOfDay ->
                NightCurfewStage.NIGHT_HARD_CURFEW
            totalMin >= p.windDownStartMinuteOfDay ->
                NightCurfewStage.EVENING_WIND_DOWN
            else ->
                NightCurfewStage.DAYTIME
        }
    }

    /**
     * Hard Sleep Curfew (23:30-06:30) survival-only packages.
     * Browsers, Tier-2 utilities, unclassified 3rd-party apps, Tier-3 entertainment,
     * Gemini (handled via 5m grace), and WeChat (handled via 5m grace) are NOT unconditionally whitelisted here.
     */
    fun isHardCurfewSurvivalEssential(
        pkg: String?,
        ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
        dynamicImePackages: Set<String> = emptySet(),
    ): Boolean {
        val clean = pkg?.trim().orEmpty()
        if (clean.isEmpty()) return true
        if (clean == ownPackage || clean == ProtectedAppPolicy.SHIZUKU_PACKAGE) return true
        if (clean == "android" || clean == "com.android.systemui") return true
        if (clean in dynamicImePackages) return true
        if (clean in ProtectedAppPolicy.PHONE_AND_SMS_PACKAGES) return true
        if (clean in SURVIVAL_CLOCK_PACKAGES) return true
        if (clean in SURVIVAL_CAMERA_PACKAGES) return true
        if (clean in SURVIVAL_SETTINGS_PACKAGES) return true
        if (clean in SURVIVAL_CAMERA_AND_PAY) return true
        if (ProtectedAppPolicy.isCameraQrOrPermissionPackage(clean)) return true
        val low = clean.lowercase()
        if (low.contains("doubao") ||
            (low.contains("bytedance") && (low.contains("ime") || low.contains("input"))) ||
            (low.contains("larus") && (low.contains("ime") || low.contains("nova"))) ||
            (low.contains("ime") && (low.contains("inputmethod") || low.contains("sogou") || low.contains("gboard") || low.contains("baidu") || low.contains("vivo")))
        ) {
            return true
        }
        return false
    }

    fun evaluateTrialPauseRequest(
        sanctuaryMode: SanctuaryEnforcementMode,
        curfewStage: NightCurfewStage,
        mandatoryTakeoverPending: Boolean,
        pausesUsedToday: Int,
        lastPauseWallMs: Long,
        nowMs: Long,
    ): TrialPauseVerdict {
        val used = pausesUsedToday.coerceAtLeast(0)
        if (sanctuaryMode == SanctuaryEnforcementMode.STRICT_PORTAL) {
            return TrialPauseVerdict(
                allowed = false,
                durationMin = 0,
                requiredQuizCount = TRIAL_PAUSE_QUIZ_COUNT,
                remainingAfter = 0,
                reason = "当前处于「严格正向入口」模式：禁止应急暂停，请直接点圆心开跑或到防线页处理。",
            )
        }
        if (curfewStage != NightCurfewStage.DAYTIME) {
            return TrialPauseVerdict(
                allowed = false,
                durationMin = 0,
                requiredQuizCount = TRIAL_PAUSE_QUIZ_COUNT,
                remainingAfter = 0,
                reason = "${curfewStage.label}生效中：夜间收敛与护眠期禁止应急暂停锁机。",
            )
        }
        if (mandatoryTakeoverPending) {
            return TrialPauseVerdict(
                allowed = false,
                durationMin = 0,
                requiredQuizCount = TRIAL_PAUSE_QUIZ_COUNT,
                remainingAfter = (MAX_TRIAL_PAUSES_PER_DAY - used).coerceAtLeast(0),
                reason = "强接管未核销不可直接暂停，请先点击圆盘中心开跑 10 分钟或做 1 轮思维 Skill。",
            )
        }
        if (used >= MAX_TRIAL_PAUSES_PER_DAY) {
            return TrialPauseVerdict(
                allowed = false,
                durationMin = 0,
                requiredQuizCount = TRIAL_PAUSE_QUIZ_COUNT,
                remainingAfter = 0,
                reason = "今日 $MAX_TRIAL_PAUSES_PER_DAY 次应急暂停已全部用尽（核心娱乐依旧受锁）。",
            )
        }
        if (lastPauseWallMs > 0L && (nowMs - lastPauseWallMs) in 0L until TRIAL_PAUSE_COOLDOWN_MS) {
            val remMin = ((TRIAL_PAUSE_COOLDOWN_MS - (nowMs - lastPauseWallMs) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return TrialPauseVerdict(
                allowed = false,
                durationMin = 0,
                requiredQuizCount = TRIAL_PAUSE_QUIZ_COUNT,
                remainingAfter = (MAX_TRIAL_PAUSES_PER_DAY - used).coerceAtLeast(0),
                reason = "两次应急暂停须间隔 60 分钟，还需冷却 ${remMin}m（严禁连续续命）。",
            )
        }
        return TrialPauseVerdict(
            allowed = true,
            durationMin = TRIAL_PAUSE_DURATION_MIN,
            requiredQuizCount = TRIAL_PAUSE_QUIZ_COUNT,
            remainingAfter = (MAX_TRIAL_PAUSES_PER_DAY - used - 1).coerceAtLeast(0),
            reason = "连续答对 $TRIAL_PAUSE_QUIZ_COUNT 道不同题可暂停生活工具拦截 ${TRIAL_PAUSE_DURATION_MIN}m（核心娱乐黑名单保持锁定）。",
        )
    }

    fun evaluateTier2PassRequest(
        curfewStage: NightCurfewStage,
        isBlacklist: Boolean,
        isUtility: Boolean,
        requestKind: String, // "quiz_pass" | "friction_errand"
        freePassesUsedToday: Int,
        windDownPassesUsedToday: Int,
        sameAppLastPassEndMs: Long,
        nowMs: Long,
    ): Tier2PassVerdict {
        val used = freePassesUsedToday.coerceAtLeast(0)
        val remaining = (MAX_TIER2_FREE_PASSES_PER_DAY - used).coerceAtLeast(0)
        if (isBlacklist) {
            return Tier2PassVerdict(
                allowed = false,
                grantMinutes = 0,
                midSessionRecheckSec = 0,
                maxWave2Extensions = 0,
                remainingFreeToday = remaining,
                reason = "核心娱乐黑名单严禁通过刷题或连击放行：仅限用「硬验收放风存款」兑换！",
            )
        }
        if (curfewStage == NightCurfewStage.NIGHT_HARD_CURFEW) {
            return Tier2PassVerdict(
                allowed = false,
                grantMinutes = 0,
                midSessionRecheckSec = 0,
                maxWave2Extensions = 0,
                remainingFreeToday = 0,
                reason = "深夜护眠铁律生效中：已关闭所有刷题与临时放行通道，请锁明早第 1 步并休息。",
            )
        }
        if (curfewStage == NightCurfewStage.EVENING_WIND_DOWN) {
            if (requestKind != "friction_errand") {
                return Tier2PassVerdict(
                    allowed = false,
                    grantMinutes = 0,
                    midSessionRecheckSec = 0,
                    maxWave2Extensions = 0,
                    remainingFreeToday = 0,
                    reason = "22:30 晚间收敛期已关闭「刷题换时长」通道，防止越刷越晚（仅限 1 次 3m 极简办事）。",
                )
            }
            if (windDownPassesUsedToday >= MAX_WIND_DOWN_ERRAND_PASSES) {
                return Tier2PassVerdict(
                    allowed = false,
                    grantMinutes = 0,
                    midSessionRecheckSec = 0,
                    maxWave2Extensions = 0,
                    remainingFreeToday = 0,
                    reason = "今晚 22:30 后的 1 次极简办事额已用完，剩余事务请留到明天白天处理。",
                )
            }
            return Tier2PassVerdict(
                allowed = true,
                grantMinutes = 3,
                midSessionRecheckSec = 120,
                maxWave2Extensions = 0,
                remainingFreeToday = 0,
                reason = "晚间收敛期特批：仅 3m 处理收尾事务（到点直收，不可续时）。",
            )
        }

        if (sameAppLastPassEndMs > 0L && (nowMs - sameAppLastPassEndMs) in 0L until TIER2_SAME_APP_COOLDOWN_MS) {
            val remMin = ((TIER2_SAME_APP_COOLDOWN_MS - (nowMs - sameAppLastPassEndMs) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return Tier2PassVerdict(
                allowed = false,
                grantMinutes = 0,
                midSessionRecheckSec = 0,
                maxWave2Extensions = 0,
                remainingFreeToday = remaining,
                reason = "同一应用放行后须冷却 15 分钟（还需 ${remMin}m），防止刷题→放行→再刷题无限循环。",
            )
        }
        if (used >= MAX_TIER2_FREE_PASSES_PER_DAY) {
            return Tier2PassVerdict(
                allowed = false,
                grantMinutes = 0,
                midSessionRecheckSec = 0,
                maxWave2Extensions = 0,
                remainingFreeToday = 0,
                reason = "今日 $MAX_TIER2_FREE_PASSES_PER_DAY 次免费刚需/刷题放行已用尽！请先做 1 块 10m 硬验收。",
            )
        }
        val mins = if (isUtility) 5 else 4
        return Tier2PassVerdict(
            allowed = true,
            grantMinutes = mins,
            midSessionRecheckSec = 180,
            maxWave2Extensions = MAX_WAVE2_EXTENSIONS_PER_PASS,
            remainingFreeToday = (remaining - 1).coerceAtLeast(0),
            reason = "白天刚需通道：放行 ${mins}m（今日余 ${(remaining - 1).coerceAtLeast(0)}/$MAX_TIER2_FREE_PASSES_PER_DAY 次，最多续尾 1 次 2m）。",
        )
    }

    fun evaluateGeminiGovernance(
        curfewStage: NightCurfewStage,
        policy: NightCurfewPolicy,
        daytimeContinuousStreakSec: Int,
        geminiWindDownUsedSec: Int,
        geminiCurfewUsedSec: Int,
        lastValveResolvedWallMs: Long,
        rescueGraceUntilWallMs: Long,
        nowWallMs: Long,
        valveEnabled: Boolean = true,
    ): GeminiGovernanceVerdict {
        val p = policy.normalized()
        when (curfewStage) {
            NightCurfewStage.NIGHT_HARD_CURFEW -> {
                val capSec = p.geminiHardCurfewGraceMin * 60
                val remMin = ((capSec - geminiCurfewUsedSec).coerceAtLeast(0) + 59) / 60
                return if (geminiCurfewUsedSec >= capSec) {
                    GeminiGovernanceVerdict(
                        entryAllowed = false,
                        triggerAiLandingValve = false,
                        curfewBlocked = true,
                        remainingNightMin = 0,
                        reason = "深夜护眠铁律：Gemini 夜间 ${p.geminiHardCurfewGraceMin}m 紧急缓冲已满，请放下手机休息。",
                    )
                } else {
                    GeminiGovernanceVerdict(
                        entryAllowed = true,
                        triggerAiLandingValve = false,
                        curfewBlocked = false,
                        remainingNightMin = remMin.coerceAtLeast(1),
                        reason = "深夜护眠期仅余 ${remMin}m Gemini 应急定明日锚点。",
                    )
                }
            }
            NightCurfewStage.EVENING_WIND_DOWN -> {
                val capSec = p.geminiWindDownBudgetMin * 60
                val remMin = ((capSec - geminiWindDownUsedSec).coerceAtLeast(0) + 59) / 60
                return if (geminiWindDownUsedSec >= capSec) {
                    GeminiGovernanceVerdict(
                        entryAllowed = false,
                        triggerAiLandingValve = true,
                        curfewBlocked = true,
                        remainingNightMin = 0,
                        reason = "22:30 晚间收敛期 Gemini ${p.geminiWindDownBudgetMin}m 收尾额度已用完，请压成明早第 1 步并收手机。",
                    )
                } else {
                    GeminiGovernanceVerdict(
                        entryAllowed = true,
                        triggerAiLandingValve = false,
                        curfewBlocked = false,
                        remainingNightMin = remMin.coerceAtLeast(1),
                        reason = "晚间收敛期 Gemini 余 ${remMin}m。",
                    )
                }
            }
            NightCurfewStage.DAYTIME -> {
                val rescueActive = nowWallMs < rescueGraceUntilWallMs
                val inCooldown = lastValveResolvedWallMs > 0L &&
                    (nowWallMs - lastValveResolvedWallMs) in 0L until DAYTIME_AI_VALVE_COOLDOWN_MS
                val shouldValve = valveEnabled &&
                    !rescueActive &&
                    !inCooldown &&
                    daytimeContinuousStreakSec >= DAYTIME_AI_VALVE_THRESHOLD_SEC
                return GeminiGovernanceVerdict(
                    entryAllowed = true,
                    triggerAiLandingValve = shouldValve,
                    curfewBlocked = false,
                    remainingNightMin = p.geminiWindDownBudgetMin,
                    reason = if (shouldValve) {
                        "已在 Gemini 连续空聊 ${(daytimeContinuousStreakSec / 60)}m：请 30 秒压成 IF-THEN 规律或切回 10m 实操。"
                    } else {
                        "白天 Gemini 协同开放中。"
                    },
                )
            }
        }
    }

    fun evaluateEmergencyRelaxRequest(
        curfewStage: NightCurfewStage,
        usedToday: Int,
        lastUsedWallMs: Long,
        nowMs: Long,
    ): EmergencyRelaxVerdict {
        val used = usedToday.coerceAtLeast(0)
        if (curfewStage == NightCurfewStage.NIGHT_HARD_CURFEW) {
            return EmergencyRelaxVerdict(
                allowed = false,
                remainingAfter = 0,
                reason = "深夜护眠铁律期禁止开启应急放松，请锁好明早第 1 步后直接休息。",
            )
        }
        if (used >= MAX_EMERGENCY_RELAX_PER_DAY) {
            return EmergencyRelaxVerdict(
                allowed = false,
                remainingAfter = 0,
                reason = "今日应急 1 分钟放松次数（$MAX_EMERGENCY_RELAX_PER_DAY/$MAX_EMERGENCY_RELAX_PER_DAY）已用尽。",
            )
        }
        if (lastUsedWallMs > 0L && nowMs > lastUsedWallMs && (nowMs - lastUsedWallMs) < EMERGENCY_RELAX_COOLDOWN_MS) {
            val remMin = (((EMERGENCY_RELAX_COOLDOWN_MS - (nowMs - lastUsedWallMs)) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return EmergencyRelaxVerdict(
                allowed = false,
                remainingAfter = (MAX_EMERGENCY_RELAX_PER_DAY - used).coerceAtLeast(0),
                reason = "应急放松冷却中（还差 ${remMin}m）：仅缓和弹窗、不可频繁连用。",
            )
        }
        val remAfter = (MAX_EMERGENCY_RELAX_PER_DAY - used - 1).coerceAtLeast(0)
        return EmergencyRelaxVerdict(
            allowed = true,
            remainingAfter = remAfter,
            reason = "已批准 1 分钟应急弹窗静默（核心黑名单仍保持冻结，今日余 $remAfter/$MAX_EMERGENCY_RELAX_PER_DAY 次）。",
        )
    }
}
