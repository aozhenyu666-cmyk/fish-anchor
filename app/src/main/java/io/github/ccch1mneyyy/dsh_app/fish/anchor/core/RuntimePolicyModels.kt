package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * External versioned runtime hot policy (`filesDir/config/runtime_policy.json`).
 * Zero hardcoded lock thresholds, redemption ratios, or prompt templates scattered in code.
 */
enum class DayModeOverride(val code: String, val label: String) {
    AUTO_CALENDAR("auto_calendar", "按日历自动"),
    FORCE_WORKDAY("force_workday", "强制工作日"),
    FORCE_WEEKEND("force_weekend", "强制周末"),
    ;

    companion object {
        fun fromCode(raw: String?): DayModeOverride =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: AUTO_CALENDAR
    }
}

data class BusyWindow(
    val startMin: Int,
    val endMin: Int,
    val label: String = "专注忙时",
) {
    fun contains(minuteOfDay: Int): Boolean =
        if (startMin <= endMin) minuteOfDay in startMin until endMin
        else minuteOfDay >= startMin || minuteOfDay < endMin

    fun toMap(): Map<String, Any?> = mapOf("startMin" to startMin, "endMin" to endMin, "label" to label)

    companion object {
        fun fromMap(m: Map<*, *>): BusyWindow? {
            val s = (m["startMin"] as? Number)?.toInt() ?: return null
            val e = (m["endMin"] as? Number)?.toInt() ?: return null
            return BusyWindow(s.coerceIn(0, 1439), e.coerceIn(0, 1440), (m["label"] as? String).orEmpty().ifBlank { "专注忙时" })
        }
    }
}

data class DayModeTruthConfig(
    val mode: DayModeOverride = DayModeOverride.AUTO_CALENDAR,
    val overrideUntilMs: Long = 0L,
    /** Calendar.SATURDAY = 7, Calendar.SUNDAY = 1 in java.util.Calendar; store ISO 1=Mon..7=Sun here. */
    val weekendIsoDays: List<Int> = listOf(6, 7),
    val busyWindows: List<BusyWindow> = listOf(
        BusyWindow(8 * 60 + 30, 12 * 60, "上午忙时"),
        BusyWindow(14 * 60, 18 * 60 + 30, "下午忙时"),
        BusyWindow(19 * 60 + 30, 22 * 60, "晚间忙时"),
    ),
    /** ISO days whose nights (22:30 -> next 06:30) exempt hard curfew (default Fri=5, Sat=6). */
    val curfewExemptNightIsoDays: List<Int> = listOf(5, 6),
    val windDownStartMin: Int = 22 * 60 + 30,
    val hardCurfewStartMin: Int = 23 * 60 + 30,
    val wakeEndMin: Int = 6 * 60 + 30,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "mode" to mode.code,
        "overrideUntilMs" to overrideUntilMs,
        "weekendIsoDays" to weekendIsoDays,
        "busyWindows" to busyWindows.map { it.toMap() },
        "curfewExemptNightIsoDays" to curfewExemptNightIsoDays,
        "windDownStartMin" to windDownStartMin,
        "hardCurfewStartMin" to hardCurfewStartMin,
        "wakeEndMin" to wakeEndMin,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): DayModeTruthConfig {
            if (m == null) return DayModeTruthConfig()
            val wk = (m["weekendIsoDays"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.filter { it in 1..7 }
                ?.distinct().orEmpty().ifEmpty { listOf(6, 7) }
            val ex = (m["curfewExemptNightIsoDays"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.filter { it in 1..7 }
                ?.distinct().orEmpty().ifEmpty { listOf(5, 6) }
            val bw = (m["busyWindows"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(BusyWindow::fromMap) }
                .orEmpty().ifEmpty { DayModeTruthConfig().busyWindows }
            return DayModeTruthConfig(
                mode = DayModeOverride.fromCode(m["mode"] as? String),
                overrideUntilMs = (m["overrideUntilMs"] as? Number)?.toLong() ?: 0L,
                weekendIsoDays = wk,
                busyWindows = bw,
                curfewExemptNightIsoDays = ex,
                windDownStartMin = ((m["windDownStartMin"] as? Number)?.toInt() ?: (22 * 60 + 30)).coerceIn(18 * 60, 23 * 60 + 50),
                hardCurfewStartMin = ((m["hardCurfewStartMin"] as? Number)?.toInt() ?: (23 * 60 + 30)).coerceIn(20 * 60, 23 * 60 + 59),
                wakeEndMin = ((m["wakeEndMin"] as? Number)?.toInt() ?: (6 * 60 + 30)).coerceIn(4 * 60, 10 * 60),
            )
        }
    }
}

data class ThreeTierGuardConfig(
    val bufferSinglePassMin: Int = 5,
    val bufferDailyMaxPasses: Int = 4,
    val bufferSameAppCooldownMin: Int = 15,
    val bufferDailyCapMin: Int = 25,
    val workdayEntDailyHardCapMin: Int = 15,
    val weekendEntDailyHardCapMin: Int = 45,
    val rolling10mEntHopCapSec: Int = 90,
    val forceRefreezeOnCap: Boolean = true,
) {
    fun normalized(): ThreeTierGuardConfig = copy(
        bufferSinglePassMin = bufferSinglePassMin.coerceIn(2, 15),
        bufferDailyMaxPasses = bufferDailyMaxPasses.coerceIn(1, 12),
        bufferSameAppCooldownMin = bufferSameAppCooldownMin.coerceIn(5, 60),
        bufferDailyCapMin = bufferDailyCapMin.coerceIn(5, 90),
        workdayEntDailyHardCapMin = workdayEntDailyHardCapMin.coerceIn(5, 120),
        weekendEntDailyHardCapMin = weekendEntDailyHardCapMin.coerceIn(10, 240),
        rolling10mEntHopCapSec = rolling10mEntHopCapSec.coerceIn(30, 300),
    )

    fun toMap(): Map<String, Any?> = mapOf(
        "bufferSinglePassMin" to bufferSinglePassMin,
        "bufferDailyMaxPasses" to bufferDailyMaxPasses,
        "bufferSameAppCooldownMin" to bufferSameAppCooldownMin,
        "bufferDailyCapMin" to bufferDailyCapMin,
        "workdayEntDailyHardCapMin" to workdayEntDailyHardCapMin,
        "weekendEntDailyHardCapMin" to weekendEntDailyHardCapMin,
        "rolling10mEntHopCapSec" to rolling10mEntHopCapSec,
        "forceRefreezeOnCap" to forceRefreezeOnCap,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): ThreeTierGuardConfig {
            if (m == null) return ThreeTierGuardConfig()
            return ThreeTierGuardConfig(
                bufferSinglePassMin = (m["bufferSinglePassMin"] as? Number)?.toInt() ?: 5,
                bufferDailyMaxPasses = (m["bufferDailyMaxPasses"] as? Number)?.toInt() ?: 4,
                bufferSameAppCooldownMin = (m["bufferSameAppCooldownMin"] as? Number)?.toInt() ?: 15,
                bufferDailyCapMin = (m["bufferDailyCapMin"] as? Number)?.toInt() ?: 25,
                workdayEntDailyHardCapMin = (m["workdayEntDailyHardCapMin"] as? Number)?.toInt() ?: 15,
                weekendEntDailyHardCapMin = (m["weekendEntDailyHardCapMin"] as? Number)?.toInt() ?: 45,
                rolling10mEntHopCapSec = (m["rolling10mEntHopCapSec"] as? Number)?.toInt() ?: 90,
                forceRefreezeOnCap = (m["forceRefreezeOnCap"] as? Boolean) ?: true,
            ).normalized()
        }
    }
}

data class RewardRedemptionConfig(
    /** Workday busy window: costMultiplier = 2.0 means 2m earned bank = 1m pass. */
    val busyCostMultiplier: Double = 2.0,
    val busySinglePassMaxMin: Int = 8,
    val busyGlobalCooldownMin: Int = 25,
    /** Workday idle / lunch / weekend: relaxed ratio + shorter cooldown. */
    val idleCostMultiplier: Double = 1.0,
    val idleSinglePassMaxMin: Int = 15,
    val weekendSinglePassMaxMin: Int = 20,
    val idleGlobalCooldownMin: Int = 12,
    /** Hard minimum gap after ANY app redemption ends before ANY entertainment/buffer redemption can happen again. */
    val antiStackingEnabled: Boolean = true,
) {
    fun normalized(): RewardRedemptionConfig = copy(
        busyCostMultiplier = busyCostMultiplier.coerceIn(1.0, 4.0),
        busySinglePassMaxMin = busySinglePassMaxMin.coerceIn(2, 15),
        busyGlobalCooldownMin = busyGlobalCooldownMin.coerceIn(5, 60),
        idleCostMultiplier = idleCostMultiplier.coerceIn(0.5, 2.0),
        idleSinglePassMaxMin = idleSinglePassMaxMin.coerceIn(5, 30),
        weekendSinglePassMaxMin = weekendSinglePassMaxMin.coerceIn(5, 45),
        idleGlobalCooldownMin = idleGlobalCooldownMin.coerceIn(3, 45),
    )

    fun toMap(): Map<String, Any?> = mapOf(
        "busyCostMultiplier" to busyCostMultiplier,
        "busySinglePassMaxMin" to busySinglePassMaxMin,
        "busyGlobalCooldownMin" to busyGlobalCooldownMin,
        "idleCostMultiplier" to idleCostMultiplier,
        "idleSinglePassMaxMin" to idleSinglePassMaxMin,
        "weekendSinglePassMaxMin" to weekendSinglePassMaxMin,
        "idleGlobalCooldownMin" to idleGlobalCooldownMin,
        "antiStackingEnabled" to antiStackingEnabled,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): RewardRedemptionConfig {
            if (m == null) return RewardRedemptionConfig()
            return RewardRedemptionConfig(
                busyCostMultiplier = (m["busyCostMultiplier"] as? Number)?.toDouble() ?: 2.0,
                busySinglePassMaxMin = (m["busySinglePassMaxMin"] as? Number)?.toInt() ?: 8,
                busyGlobalCooldownMin = (m["busyGlobalCooldownMin"] as? Number)?.toInt() ?: 25,
                idleCostMultiplier = (m["idleCostMultiplier"] as? Number)?.toDouble() ?: 1.0,
                idleSinglePassMaxMin = (m["idleSinglePassMaxMin"] as? Number)?.toInt() ?: 15,
                weekendSinglePassMaxMin = (m["weekendSinglePassMaxMin"] as? Number)?.toInt() ?: 20,
                idleGlobalCooldownMin = (m["idleGlobalCooldownMin"] as? Number)?.toInt() ?: 12,
                antiStackingEnabled = (m["antiStackingEnabled"] as? Boolean) ?: true,
            ).normalized()
        }
    }
}

data class ExternalIngestConfig(
    val enabled: Boolean = false,
    val gmailForwardingEnabled: Boolean = false,
    val providerPreset: String = "agent_r_custom",
    val baseUrl: String = "",
    val syncEndpoint: String = "/api/v1/fragments",
    val httpMethod: String = "GET",
    val authType: String = "BEARER",
    val authHeaderName: String = "X-API-Key",
    val customHeadersJson: String = "{}",
    val pollIntervalMin: Int = 30,
    val rateLimitPerHour: Int = 30,
    val backoffSec: Int = 60,
    val cursorToken: String = "",
    val lastSyncMs: Long = 0L,
    val lastSyncStatus: String = "未同步",
) {
    fun normalized(): ExternalIngestConfig = copy(
        providerPreset = providerPreset.trim().ifBlank { "agent_r_custom" },
        baseUrl = baseUrl.trim().trimEnd('/'),
        syncEndpoint = syncEndpoint.trim().ifBlank { "/api/v1/fragments" },
        httpMethod = if (httpMethod.equals("POST", ignoreCase = true)) "POST" else "GET",
        authType = authType.trim().uppercase().takeIf { it in setOf("NONE", "BEARER", "API_KEY_HEADER", "CUSTOM") } ?: "BEARER",
        authHeaderName = authHeaderName.trim().ifBlank { "X-API-Key" },
        customHeadersJson = customHeadersJson.trim().ifBlank { "{}" },
        pollIntervalMin = pollIntervalMin.coerceIn(0, 360),
        rateLimitPerHour = rateLimitPerHour.coerceIn(1, 300),
        backoffSec = backoffSec.coerceIn(5, 600),
        cursorToken = cursorToken.trim(),
        lastSyncStatus = lastSyncStatus.trim().ifBlank { "未同步" }.take(240),
    )

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "enabled" to enabled,
        "gmailForwardingEnabled" to gmailForwardingEnabled,
        "providerPreset" to providerPreset,
        "baseUrl" to baseUrl,
        "syncEndpoint" to syncEndpoint,
        "httpMethod" to httpMethod,
        "authType" to authType,
        "authHeaderName" to authHeaderName,
        "customHeadersJson" to customHeadersJson,
        "pollIntervalMin" to pollIntervalMin,
        "rateLimitPerHour" to rateLimitPerHour,
        "backoffSec" to backoffSec,
        "cursorToken" to cursorToken,
        "lastSyncMs" to lastSyncMs,
        "lastSyncStatus" to lastSyncStatus,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): ExternalIngestConfig {
            if (m == null) return ExternalIngestConfig()
            return ExternalIngestConfig(
                enabled = (m["enabled"] as? Boolean) ?: false,
                gmailForwardingEnabled = (m["gmailForwardingEnabled"] as? Boolean) ?: false,
                providerPreset = (m["providerPreset"] as? String).orEmpty().ifBlank { "agent_r_custom" },
                baseUrl = (m["baseUrl"] as? String).orEmpty(),
                syncEndpoint = (m["syncEndpoint"] as? String).orEmpty().ifBlank { "/api/v1/fragments" },
                httpMethod = (m["httpMethod"] as? String).orEmpty().ifBlank { "GET" },
                authType = (m["authType"] as? String).orEmpty().ifBlank { "BEARER" },
                authHeaderName = (m["authHeaderName"] as? String).orEmpty().ifBlank { "X-API-Key" },
                customHeadersJson = (m["customHeadersJson"] as? String).orEmpty().ifBlank { "{}" },
                pollIntervalMin = (m["pollIntervalMin"] as? Number)?.toInt() ?: 30,
                rateLimitPerHour = (m["rateLimitPerHour"] as? Number)?.toInt() ?: 30,
                backoffSec = (m["backoffSec"] as? Number)?.toInt() ?: 60,
                cursorToken = (m["cursorToken"] as? String).orEmpty(),
                lastSyncMs = (m["lastSyncMs"] as? Number)?.toLong() ?: 0L,
                lastSyncStatus = (m["lastSyncStatus"] as? String).orEmpty().ifBlank { "未同步" },
            ).normalized()
        }
    }
}

data class RuntimePolicyConfig(
    val version: Int = 1,
    val updatedAtMs: Long = 0L,
    val updatedBy: String = "default",
    val changeReason: String = "初始出厂默认策略",
    val dayModeTruth: DayModeTruthConfig = DayModeTruthConfig(),
    val threeTier: ThreeTierGuardConfig = ThreeTierGuardConfig(),
    val redemption: RewardRedemptionConfig = RewardRedemptionConfig(),
    val defaultBlockMin: Int = 15,
    val lateLaunchGraceMin: Int = 5,
    val choreSlotMinute: Int = 17 * 60 + 30,
    val morningCheckMinute: Int = 8 * 60 + 30,
    val middayCheckMinute: Int = 13 * 60 + 30,
    val eveningCheckMinute: Int = 21 * 60 + 30,
    val autoTuneEnabled: Boolean = true,
    /** User-controlled Gmail forwarding toggle (hard scope guardrail fully removed in Companion Next). */
    val gmailForwardingEnabled: Boolean = false,
    val externalIngest: ExternalIngestConfig = ExternalIngestConfig(),
    val githubRepoSlug: String = "",
    val promptInterrogate: String = "你是冷面严谨但支持落地的排期质询官。结合我的历史偏差，对新建排期直接指出 1 个最大漏洞并提出更小可验证动作。",
    val promptCounterfactual: String = "你是苏格拉底式变条件挑刺教练。绝不给现成答案，紧扣我刚锁定的结论抛出 1 个反事实条件变化逼我推演边界。",
    val promptMorningReflect: String = "基于昨日回响修正和今日待办，用 2 句大白话帮我钉死第 1 个 10 分钟物理动作。",
    val promptEveningCompare: String = "对比今日预测耗时与实际执行偏差，给出 1 条明天可直接应用的最小策略调整。",
) {
    fun normalized(): RuntimePolicyConfig = copy(
        version = version.coerceAtLeast(1),
        threeTier = threeTier.normalized(),
        redemption = redemption.normalized(),
        externalIngest = externalIngest.normalized(),
        defaultBlockMin = defaultBlockMin.coerceIn(10, 60),
        lateLaunchGraceMin = lateLaunchGraceMin.coerceIn(2, 20),
        choreSlotMinute = choreSlotMinute.coerceIn(6 * 60, 23 * 60 + 30),
        morningCheckMinute = morningCheckMinute.coerceIn(5 * 60, 11 * 60),
        middayCheckMinute = middayCheckMinute.coerceIn(11 * 60 + 30, 16 * 60),
        eveningCheckMinute = eveningCheckMinute.coerceIn(19 * 60, 23 * 60 + 30),
        gmailForwardingEnabled = gmailForwardingEnabled,
    )

    fun toJson(): String = AnchorJson.encode(
        linkedMapOf<String, Any?>(
            "version" to version,
            "updatedAtMs" to updatedAtMs,
            "updatedBy" to updatedBy,
            "changeReason" to changeReason,
            "dayModeTruth" to dayModeTruth.toMap(),
            "threeTier" to threeTier.toMap(),
            "redemption" to redemption.toMap(),
            "defaultBlockMin" to defaultBlockMin,
            "lateLaunchGraceMin" to lateLaunchGraceMin,
            "choreSlotMinute" to choreSlotMinute,
            "morningCheckMinute" to morningCheckMinute,
            "middayCheckMinute" to middayCheckMinute,
            "eveningCheckMinute" to eveningCheckMinute,
            "autoTuneEnabled" to autoTuneEnabled,
            "gmailForwardingEnabled" to gmailForwardingEnabled,
            "externalIngest" to externalIngest.toMap(),
            "githubRepoSlug" to githubRepoSlug,
            "promptInterrogate" to promptInterrogate,
            "promptCounterfactual" to promptCounterfactual,
            "promptMorningReflect" to promptMorningReflect,
            "promptEveningCompare" to promptEveningCompare,
        ),
    )

    fun toMap(): Map<String, Any?> = mapOf(
        "version" to version,
        "updatedAtMs" to updatedAtMs,
        "updatedBy" to updatedBy,
        "changeReason" to changeReason,
        "dayModeTruth" to dayModeTruth.toMap(),
        "threeTier" to threeTier.toMap(),
        "redemption" to redemption.toMap(),
        "defaultBlockMin" to defaultBlockMin,
        "lateLaunchGraceMin" to lateLaunchGraceMin,
        "choreSlotMinute" to choreSlotMinute,
        "morningCheckMinute" to morningCheckMinute,
        "middayCheckMinute" to middayCheckMinute,
        "eveningCheckMinute" to eveningCheckMinute,
        "autoTuneEnabled" to autoTuneEnabled,
        "gmailForwardingEnabled" to gmailForwardingEnabled,
        "externalIngest" to externalIngest.toMap(),
        "githubRepoSlug" to githubRepoSlug,
        "promptInterrogate" to promptInterrogate,
        "promptCounterfactual" to promptCounterfactual,
        "promptMorningReflect" to promptMorningReflect,
        "promptEveningCompare" to promptEveningCompare,
    )

    companion object {
        fun fromJson(raw: String?): RuntimePolicyConfig {
            if (raw.isNullOrBlank()) return RuntimePolicyConfig()
            val m = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return RuntimePolicyConfig()
            val gmailFlag = (m["gmailForwardingEnabled"] as? Boolean) ?: false
            val ingestMap = m["externalIngest"] as? Map<*, *>
            val parsedIngest = ExternalIngestConfig.fromMap(ingestMap).let {
                if (ingestMap == null) it.copy(gmailForwardingEnabled = gmailFlag) else it
            }
            return RuntimePolicyConfig(
                version = (m["version"] as? Number)?.toInt() ?: 1,
                updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0L,
                updatedBy = (m["updatedBy"] as? String).orEmpty().ifBlank { "default" },
                changeReason = (m["changeReason"] as? String).orEmpty().ifBlank { "读取外置策略" },
                dayModeTruth = DayModeTruthConfig.fromMap(m["dayModeTruth"] as? Map<*, *>),
                threeTier = ThreeTierGuardConfig.fromMap(m["threeTier"] as? Map<*, *>),
                redemption = RewardRedemptionConfig.fromMap(m["redemption"] as? Map<*, *>),
                defaultBlockMin = (m["defaultBlockMin"] as? Number)?.toInt() ?: 15,
                lateLaunchGraceMin = (m["lateLaunchGraceMin"] as? Number)?.toInt() ?: 5,
                choreSlotMinute = (m["choreSlotMinute"] as? Number)?.toInt() ?: (17 * 60 + 30),
                morningCheckMinute = (m["morningCheckMinute"] as? Number)?.toInt() ?: (8 * 60 + 30),
                middayCheckMinute = (m["middayCheckMinute"] as? Number)?.toInt() ?: (13 * 60 + 30),
                eveningCheckMinute = (m["eveningCheckMinute"] as? Number)?.toInt() ?: (21 * 60 + 30),
                autoTuneEnabled = (m["autoTuneEnabled"] as? Boolean) ?: true,
                gmailForwardingEnabled = gmailFlag,
                externalIngest = parsedIngest,
                githubRepoSlug = (m["githubRepoSlug"] as? String).orEmpty(),
                promptInterrogate = (m["promptInterrogate"] as? String).orEmpty().ifBlank { RuntimePolicyConfig().promptInterrogate },
                promptCounterfactual = (m["promptCounterfactual"] as? String).orEmpty().ifBlank { RuntimePolicyConfig().promptCounterfactual },
                promptMorningReflect = (m["promptMorningReflect"] as? String).orEmpty().ifBlank { RuntimePolicyConfig().promptMorningReflect },
                promptEveningCompare = (m["promptEveningCompare"] as? String).orEmpty().ifBlank { RuntimePolicyConfig().promptEveningCompare },
            ).normalized()
        }
    }
}
